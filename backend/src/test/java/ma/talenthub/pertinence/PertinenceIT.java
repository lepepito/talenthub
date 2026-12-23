package ma.talenthub.pertinence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Recette « 500 CV annotés analysés et classés en moins de 10 minutes, avec rapport de pertinence »
 * (§12 du cahier des charges). Les CV passent par l'API publique, comme ceux de vrais candidats.
 *
 * <p>Hors de la suite ordinaire : {@code mvn verify -Ppertinence} (Tesseract requis). Le rapport,
 * les étiquettes et les CV sont écrits dans {@code target/pertinence/}.
 */
@Tag("pertinence")
class PertinenceIT extends IntegrationTest {

    private static final long SEED = Long.getLong("pertinence.seed", 2026);
    private static final int COUNT = Integer.getInteger("pertinence.count", 500);
    /** CV envoyés un à un, file vide, pour mesurer le délai d'analyse d'un seul CV. */
    private static final int ALONE = Math.min(30, COUNT / 5);

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private Clock clock;

    @Autowired
    private PlatformTransactionManager transactions;

    private record Result(CvCorpus.Person person, CvCorpus.Verdict verdict, Integer score, int rank,
            boolean toReview) {
    }

    @Test
    void retainedProfilesAreInTheTopThirdWithinTenMinutes() throws Exception {
        List<CvCorpus.Person> people = CvCorpus.generate(SEED, COUNT, YearMonth.now(clock));
        Path output = Path.of("target", "pertinence");
        Files.createDirectories(output.resolve("cv"));
        Map<String, byte[]> documents = new LinkedHashMap<>();
        for (CvCorpus.Person person : people) {
            byte[] document = CvRenderer.render(person);
            documents.put(person.slug(), document);
            Files.write(output.resolve("cv").resolve(fileName(person)), document);
        }

        Tenant company = registerCompany("Pertinence");
        JsonNode offer = publishOffer(company);
        String applications = "/api/v1/offers/" + offer.path("id").asString() + "/applications";

        List<Duration> alone = new ArrayList<>();
        Map<CvCorpus.Format, List<Duration>> aloneByFormat = new LinkedHashMap<>();
        long start = System.nanoTime();
        for (CvCorpus.Person person : people.subList(0, ALONE)) {
            long sent = System.nanoTime();
            submit(company, offer, person, documents.get(person.slug()));
            awaitQueue();
            Duration elapsed = Duration.ofNanos(System.nanoTime() - sent);
            alone.add(elapsed);
            aloneByFormat.computeIfAbsent(person.format(), f -> new ArrayList<>()).add(elapsed);
        }
        long burst = System.nanoTime();
        for (CvCorpus.Person person : people.subList(ALONE, people.size())) {
            submit(company, offer, person, documents.get(person.slug()));
        }
        Duration received = Duration.ofNanos(System.nanoTime() - burst);
        awaitQueue();
        Duration total = Duration.ofNanos(System.nanoTime() - start);

        long failed = jdbc.sql("select count(*) from background_job where tenant_id = :tenant and status = 'FAILED'")
                .param("tenant", company.companyId())
                .query(Long.class)
                .single();

        List<Result> results = rank(company, applications, people);
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        int modelVersion = TenantContext.call(company.companyId(), () -> transaction.execute(status ->
                jdbc.sql("select max(model_version) from match_score").query(Integer.class).single()));
        String report = report(results, total, received, alone, aloneByFormat, failed, modelVersion);
        Files.writeString(output.resolve("rapport.md"), report, StandardCharsets.UTF_8);
        Files.writeString(output.resolve("annotations.csv"), annotations(results), StandardCharsets.UTF_8);
        Files.writeString(output.resolve("analyses.jsonl"), analyses(company, people), StandardCharsets.UTF_8);
        System.out.println(report);

        assertThat(results).hasSize(COUNT);
        assertThat(total).isLessThan(Duration.ofMinutes(10));
        assertThat(recall(results, COUNT, r -> true)).as("retenus dans le premier tiers").isGreaterThanOrEqualTo(0.8);
    }

    private JsonNode publishOffer(Tenant company) throws Exception {
        String body = """
                {"title":"Développeur Java Spring Boot","language":"fr","city":"Casablanca","workMode":"HYBRID",
                 "contractType":"CDI","minExperienceYears":2,"educationLevel":"BAC3","salaryMin":12000,
                 "salaryMax":18000,"salaryPeriod":"MONTH",
                 "description":"Services back-end d'une plateforme de paiement : API REST, PostgreSQL, Docker.",
                 "skills":[{"name":"Java","weight":5,"required":true},{"name":"Spring Boot","weight":4,"required":false},
                           {"name":"SQL","weight":2,"required":false},{"name":"API REST","weight":2,"required":false},
                           {"name":"Docker","weight":2,"required":false},{"name":"Git","weight":1,"required":false}],
                 "languages":[{"code":"fr","level":"B2","required":true},{"code":"en","level":"B1","required":false}],
                 "questions":[]}""";
        JsonNode offer = send(company, post("/api/v1/offers"), body, 201);
        return send(company, post("/api/v1/offers/" + offer.path("id").asString() + "/publish"), null, 200);
    }

    private void submit(Tenant company, JsonNode offer, CvCorpus.Person person, byte[] cv) throws Exception {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("firstName", person.firstName());
        form.put("lastName", person.lastName());
        form.put("email", person.email());
        form.put("phone", person.phone());
        form.put("city", person.city());
        form.put("consent", true);
        form.put("expectedSalary", person.expectedSalary());
        form.put("locale", person.language());
        form.put("answers", Map.of());
        var response = mvc.perform(multipart("/api/v1/public/companies/" + company.slug() + "/offers/"
                        + offer.path("slug").asString() + "/applications")
                .file(new MockMultipartFile("application", "", MediaType.APPLICATION_JSON_VALUE,
                        json.writeValueAsBytes(form)))
                .file(new MockMultipartFile("cv", fileName(person), null, cv))).andReturn().getResponse();
        assertThat(response.getStatus()).as("%s %s", person.slug(), response.getContentAsString()).isEqualTo(202);
    }

    private static String fileName(CvCorpus.Person person) {
        return person.slug() + "." + person.format().name().toLowerCase(Locale.ROOT);
    }

    /** Attend que la lecture des CV et le calcul des scores soient finis. */
    private void awaitQueue() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofMinutes(12).toNanos();
        while (jdbc.sql("""
                select count(*) from background_job
                where status in ('PENDING', 'RUNNING') and type in ('cv.parse', 'application.score')
                """).query(Long.class).single() > 0) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Traitement non terminé en 12 minutes");
            }
            Thread.sleep(100);
        }
    }

    /** Le classement tel que le recruteur le voit avec le tri « Meilleure adéquation ». */
    private List<Result> rank(Tenant company, String applications, List<CvCorpus.Person> people) throws Exception {
        Map<String, CvCorpus.Person> byEmail = people.stream()
                .collect(Collectors.toMap(CvCorpus.Person::email, Function.identity()));
        List<JsonNode> cards = send(company, get(applications), null, 200).path("applications").values().stream()
                .sorted(Comparator.<JsonNode>comparingInt(c -> c.path("score").asInt(-1)).reversed()
                        .thenComparing(c -> c.path("appliedAt").asString(), Comparator.reverseOrder()))
                .toList();
        List<Result> results = new ArrayList<>();
        for (int i = 0; i < cards.size(); i++) {
            JsonNode card = cards.get(i);
            CvCorpus.Person person = byEmail.get(card.path("email").asString());
            results.add(new Result(person, CvCorpus.judge(person),
                    card.path("score").isNumber() ? card.path("score").asInt() : null, i + 1,
                    card.path("knockoutStatus").asString().equals("TO_REVIEW")));
        }
        return results;
    }

    /** Part des profils à retenir (parmi ceux du filtre) classés dans le premier tiers. */
    private static double recall(List<Result> results, int total, Predicate<Result> filter) {
        List<Result> retained = results.stream().filter(r -> r.verdict().retained()).filter(filter).toList();
        int third = (total + 2) / 3;
        return retained.isEmpty() ? 1 : retained.stream().filter(r -> r.rank() <= third).count()
                / (double) retained.size();
    }

    private String report(List<Result> results, Duration total, Duration received, List<Duration> alone,
            Map<CvCorpus.Format, List<Duration>> aloneByFormat, long failed, int modelVersion) {
        int third = (results.size() + 2) / 3;
        long retained = results.stream().filter(r -> r.verdict().retained()).count();
        long inThird = results.stream().limit(third).filter(r -> r.verdict().retained()).count();
        long inRetainedCount = results.stream().limit(retained).filter(r -> r.verdict().retained()).count();
        double averagePrecision = 0;
        double dcg = 0;
        double idealDcg = 0;
        int found = 0;
        for (Result r : results) {
            if (r.verdict().retained()) {
                found++;
                averagePrecision += found / (double) r.rank();
                dcg += 1 / (Math.log(r.rank() + 1) / Math.log(2));
            }
        }
        for (int i = 1; i <= retained; i++) {
            idealDcg += 1 / (Math.log(i + 1) / Math.log(2));
        }
        averagePrecision /= retained;

        StringBuilder md = new StringBuilder();
        md.append("# Rapport de pertinence du classement\n\n");
        md.append("Jeu synthétique de ").append(results.size()).append(" CV (graine ").append(SEED)
                .append("), classé le ").append(LocalDate.now(clock)).append(" pour l'offre « Développeur Java Spring Boot » ")
                .append("(modèle de score version ").append(modelVersion).append("). Les étiquettes viennent du parcours qui a servi à rédiger ")
                .append("chaque CV, selon la grille d'un recruteur décrite dans `CvCorpus.judge`, jamais du score.\n\n");

        md.append("## Résultats\n\n");
        md.append("| Mesure | Résultat | Exigence |\n|---|---|---|\n");
        row(md, "Profils à retenir dans le premier tiers (" + third + " premiers)",
                percent(inThird / (double) retained) + " (" + inThird + " sur " + retained + ")", "au moins 80 %");
        row(md, "Temps total : réception, lecture et classement", minutes(total), "moins de 10 min");
        row(md, "Dont envoi en rafale des " + (results.size() - ALONE) + " derniers", minutes(received), "");
        row(md, "Analyse d'un CV seul, médiane / maximum",
                seconds(median(alone)) + " / " + seconds(alone.stream().max(Duration::compareTo).orElseThrow()),
                "moins de 10 s");
        row(md, "Précision sur les " + retained + " premiers", percent(inRetainedCount / (double) retained), "");
        row(md, "Précision moyenne (AP)", decimal(averagePrecision), "");
        row(md, "nDCG", decimal(dcg / idealDcg), "");
        row(md, "Traitements en échec", String.valueOf(failed), "");
        row(md, "Profils à retenir signalés « À vérifier »",
                String.valueOf(results.stream().filter(r -> r.verdict().retained() && r.toReview()).count()),
                "jamais refusés automatiquement");
        List<Result> wrong = results.stream().limit(retained).filter(r -> !r.verdict().retained()).toList();
        row(md, "Profils à écarter parmi les " + retained + " premiers, dont signalés « À vérifier »",
                wrong.size() + ", dont " + wrong.stream().filter(Result::toReview).count(), "");

        md.append("\nUn classement au hasard placerait environ 33 % des profils à retenir dans le premier tiers. ")
                .append("Les profils à retenir ne sont que ").append(Math.round(retained * 100.0 / results.size()))
                .append(" % du jeu : la précision sur les premiers rangs est donc une mesure plus exigeante que le ")
                .append("seuil demandé. Les profils à écarter qui s'y glissent manquent un critère que le score compte ")
                .append("en partie seulement : un peu moins d'expérience que demandé, un français un cran sous le ")
                .append("niveau exigé ou des prétentions au-dessus du budget. Le détail du score le montre au ")
                .append("recruteur, et seuls les critères éliminatoires de l'offre signalent la candidature.\n");

        md.append("\n## Comment reproduire\n\n")
                .append("`mvn verify -Ppertinence` (Docker et Tesseract français, anglais, arabe requis). Le jeu est ")
                .append("régénéré à partir de sa graine ; `-Dpertinence.seed` et `-Dpertinence.count` la changent. Les ")
                .append("règles de lecture ont été mises au point sur la graine 1, puis mesurées sur la graine 2026.\n");
        md.append("\n## Selon le format et la langue du CV\n\n");
        md.append("| CV | Nombre | À retenir | Dans le premier tiers | Analyse seule (médiane) |\n|---|---|---|---|---|\n");
        for (CvCorpus.Format format : CvCorpus.Format.values()) {
            Predicate<Result> filter = r -> r.person().format() == format;
            group(md, format.name(), results, filter,
                    aloneByFormat.containsKey(format) ? seconds(median(aloneByFormat.get(format))) : "");
        }
        for (String language : List.of("fr", "en", "ar")) {
            group(md, Map.of("fr", "Français", "en", "Anglais", "ar", "Arabe").get(language), results,
                    r -> r.person().language().equals(language), "");
        }
        group(md, "Deux colonnes", results, r -> r.person().layout() == 3 && r.person().format() != CvCorpus.Format.PNG,
                "");

        md.append("\n## Selon le parcours\n\n");
        md.append("| Parcours | Nombre | À retenir | Score moyen | Dans le premier tiers |\n|---|---|---|---|---|\n");
        for (CvCorpus.Track track : CvCorpus.Track.values()) {
            List<Result> group = results.stream().filter(r -> r.person().track() == track).toList();
            if (group.isEmpty()) {
                continue;
            }
            md.append("| ").append(track.name()).append(" | ").append(group.size()).append(" | ")
                    .append(group.stream().filter(r -> r.verdict().retained()).count()).append(" | ")
                    .append(Math.round(group.stream().mapToInt(r -> r.score() == null ? 0 : r.score()).average()
                            .orElse(0)))
                    .append(" | ").append(group.stream().filter(r -> r.rank() <= third).count()).append(" |\n");
        }

        md.append("\n## Erreurs\n\nProfils à retenir classés après le premier tiers :\n\n");
        List<Result> missed = results.stream().filter(r -> r.verdict().retained() && r.rank() > third).toList();
        if (missed.isEmpty()) {
            md.append("Aucun.\n");
        } else {
            md.append("| CV | Rang | Score | Parcours | Format | Langue | Années |\n|---|---|---|---|---|---|---|\n");
            missed.forEach(r -> detail(md, r));
        }
        md.append("\nProfils à écarter les mieux classés :\n\n");
        md.append("| CV | Rang | Score | Parcours | Format | Langue | Raison de l'écart |\n|---|---|---|---|---|---|---|\n");
        results.stream().filter(r -> !r.verdict().retained()).limit(10).forEach(r -> md.append("| ")
                .append(r.person().slug()).append(" | ").append(r.rank()).append(" | ").append(r.score())
                .append(" | ").append(r.person().track()).append(" | ").append(r.person().format()).append(" | ")
                .append(r.person().language()).append(" | ").append(r.verdict().reason()).append(" |\n"));

        md.append("\n## Portée de la mesure\n\n")
                .append("Les CV sont fictifs et rédigés par un générateur : la mesure vérifie que la chaîne ")
                .append("(extraction, reconnaissance optique, lecture, score) retrouve des parcours connus à travers ")
                .append("des formats, des langues et des formulations variés. Elle ne mesure pas l'accord avec de ")
                .append("vrais recruteurs sur de vrais CV, qui demanderait des données réelles annotées avec ")
                .append("le consentement des candidats.\n");
        return md.toString();
    }

    private static void group(StringBuilder md, String name, List<Result> results, Predicate<Result> filter,
            String latency) {
        List<Result> group = results.stream().filter(filter).toList();
        long retained = group.stream().filter(r -> r.verdict().retained()).count();
        md.append("| ").append(name).append(" | ").append(group.size()).append(" | ").append(retained).append(" | ")
                .append(retained == 0 ? "—" : percent(recall(results, results.size(), filter)))
                .append(" | ").append(latency).append(" |\n");
    }

    private static void detail(StringBuilder md, Result r) {
        md.append("| ").append(r.person().slug()).append(" | ").append(r.rank()).append(" | ").append(r.score())
                .append(" | ").append(r.person().track()).append(" | ").append(r.person().format()).append(" | ")
                .append(r.person().language()).append(" | ").append(r.person().months() / 12).append(" |\n");
    }

    private static String annotations(List<Result> results) {
        StringBuilder csv = new StringBuilder(
                "cv,format,langue,mise_en_page,parcours,mois_de_metier,francais,pretentions,competences,retenu,raison,score,rang\n");
        Map<String, Result> bySlug = new HashMap<>();
        results.forEach(r -> bySlug.put(r.person().slug(), r));
        bySlug.keySet().stream().sorted().map(bySlug::get).forEach(r -> csv
                .append(r.person().slug()).append(',').append(r.person().format()).append(',')
                .append(r.person().language()).append(',')
                .append(r.person().layout() == 3 && r.person().format() != CvCorpus.Format.PNG ? "deux colonnes" : "une colonne")
                .append(',').append(r.person().track()).append(',')
                .append(r.person().months()).append(',').append(r.person().french()).append(',')
                .append(r.person().expectedSalary()).append(',').append(String.join(" ", r.person().skills()))
                .append(',').append(r.verdict().retained() ? "oui" : "non").append(",\"").append(r.verdict().reason())
                .append("\",").append(r.score()).append(',').append(r.rank()).append('\n'));
        return csv.toString();
    }

    /** Ce que la lecture et le score ont retenu de chaque CV, pour comprendre les erreurs. */
    private String analyses(Tenant company, List<CvCorpus.Person> people) {
        Map<String, String> slugs = people.stream()
                .collect(Collectors.toMap(CvCorpus.Person::email, CvCorpus.Person::slug));
        TransactionTemplate transaction = new TransactionTemplate(transactions);
        List<String> lines = TenantContext.call(company.companyId(), () -> transaction.execute(status -> jdbc.sql("""
                        select c.email, json_build_object('method', an.method, 'language', an.language,
                               'status', an.status, 'profile', an.profile, 'criteria', m.criteria,
                               'score', m.score, 'content', an.content)::text as data
                        from job_application a
                        join candidate c on c.id = a.candidate_id
                        join cv_analysis an on an.document_id = a.cv_document_id
                        left join match_score m on m.application_id = a.id""")
                .query((rs, row) -> "{\"cv\":\"" + slugs.get(rs.getString("email")) + "\",\"analyse\":"
                        + rs.getString("data") + "}")
                .list()));
        return lines.stream().sorted().collect(Collectors.joining("\n", "", "\n"));
    }

    private static void row(StringBuilder md, String... cells) {
        md.append("| ").append(String.join(" | ", cells)).append(" |\n");
    }

    private static Duration median(List<Duration> values) {
        List<Duration> sorted = values.stream().sorted().toList();
        return sorted.get(sorted.size() / 2);
    }

    private static String percent(double ratio) {
        return String.format(Locale.FRANCE, "%.1f %%", ratio * 100);
    }

    private static String decimal(double value) {
        return String.format(Locale.FRANCE, "%.3f", value);
    }

    private static String seconds(Duration duration) {
        return String.format(Locale.FRANCE, "%.1f s", duration.toMillis() / 1000.0);
    }

    private static String minutes(Duration duration) {
        return duration.toMinutes() + " min " + duration.toSecondsPart() + " s";
    }
}

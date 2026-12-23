package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipInputStream;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/**
 * Évaluations par étape (D4). La règle du cahier des charges : « les évaluations d'une étape ne sont
 * visibles des autres évaluateurs qu'une fois la leur soumise ».
 */
class EvaluationIT extends IntegrationTest {

    @Autowired
    private TenantScope tenantScope;

    @Autowired
    private JdbcClient jdbc;

    private record Member(UUID id, String name, String email, Tenant session) {
    }

    /** Une candidature reçue, son offre et les étapes de son pipeline. */
    private record Case(String offerId, String applicationId, String candidateId, String email, List<String> stages) {

        String evaluations() {
            return "/api/v1/applications/" + applicationId + "/evaluations";
        }

        String stage() {
            return stages.getFirst();
        }
    }

    @Test
    void othersStayHiddenUntilMineIsSubmitted() throws Exception {
        Tenant company = registerCompany("Atlas Avis");
        Member lina = member(company, "Lina Chraibi", "RECRUITER");
        Member omar = member(company, "Omar Tazi", "RECRUITER");
        Case c = application(company);

        JsonNode stage = stage(company, c);
        assertThat(stage.path("current").asBoolean()).isTrue();
        assertThat(stage.path("configured").asBoolean()).isFalse();
        assertThat(stage.path("criteria")).extracting(x -> x.path("label").asString())
                .containsExactly("Compétences techniques", "Résolution de problèmes", "Communication",
                        "Motivation et adéquation au poste");
        assertThat(stage.path("canEvaluate").asBoolean()).isTrue();
        assertThat(stage.path("others").isNull()).isTrue();
        List<String> ids = criteria(stage);

        // Un brouillon incomplet s'enregistre ; il n'est visible que de son auteur.
        send(company, put(c.evaluations() + "/" + c.stage()), sheet(ids, scores(3), "Brouillon secret", null), 200);
        assertThat(stage(lina.session(), c).toString()).doesNotContain("Brouillon secret");

        var incomplete = send(company, post(c.evaluations() + "/" + c.stage() + "/submit"),
                sheet(ids, scores(3), null, null), 400);
        assertThat(incomplete.path("code").asString()).isEqualTo("evaluation.incomplete");

        JsonNode mine = only(send(company, post(c.evaluations() + "/" + c.stage() + "/submit"),
                sheet(ids, scores(4, 2, 3, null), "Très solide en Java", "YES"), 200), c.stage());
        // Moyenne pondérée sur les critères notés : (4×5 + 2×3 + 3×3) / 11.
        assertThat(mine.path("mine").path("score").asDouble()).isEqualTo(3.2);
        assertThat(mine.path("canEvaluate").asBoolean()).isFalse();
        assertThat(mine.path("others")).isEmpty();
        send(company, post(c.evaluations() + "/" + c.stage() + "/submit"), sheet(ids, scores(1), null, "NO"), 409);
        send(company, put(c.evaluations() + "/" + c.stage()), sheet(ids, scores(1), null, "NO"), 409);

        // Lina sait qu'un avis est rendu, mais n'en voit rien avant d'avoir rendu le sien.
        JsonNode blind = stage(lina.session(), c);
        assertThat(blind.path("others").isNull()).isTrue();
        assertThat(blind.path("summary").isNull()).isTrue();
        assertThat(blind.toString()).doesNotContain("Très solide en Java", "Brouillon secret");
        assertThat(blind.path("evaluators")).extracting(x -> x.path("submitted").asBoolean()).containsExactly(true);
        assertThat(blind.path("canReveal").asBoolean()).isTrue();

        JsonNode after = only(send(lina.session(), post(c.evaluations() + "/" + c.stage() + "/submit"),
                sheet(ids, scores(2, 2, 2, 2), "Réservée", "NO"), 200), c.stage());
        assertThat(after.path("others")).hasSize(1);
        assertThat(after.path("others").path(0).path("comment").asString()).isEqualTo("Très solide en Java");
        assertThat(after.path("summary").path("count").asInt()).isEqualTo(2);
        assertThat(after.path("summary").path("average").asDouble()).isEqualTo(2.6);
        assertThat(after.path("summary").path("recommendations").path("YES").asInt()).isEqualTo(1);
        // Avoir rendu son avis ne permet pas de « consulter » : on voit déjà tout.
        send(lina.session(), post(c.evaluations() + "/" + c.stage() + "/reveal"), null, 409);

        // Omar consulte sans évaluer : il ne pourra plus donner son avis à cette étape.
        JsonNode seen = only(send(omar.session(), post(c.evaluations() + "/" + c.stage() + "/reveal"), null, 200),
                c.stage());
        assertThat(seen.path("others")).hasSize(2);
        assertThat(seen.path("revealed").asBoolean()).isTrue();
        assertThat(seen.path("canEvaluate").asBoolean()).isFalse();
        var late = send(omar.session(), post(c.evaluations() + "/" + c.stage() + "/submit"),
                sheet(ids, scores(4), null, "YES"), 409);
        assertThat(late.path("code").asString()).isEqualTo("evaluation.revealed");
        var asked = send(company, post(c.evaluations() + "/" + c.stage() + "/requests"),
                body(Map.of("userIds", List.of(omar.id()))), 409);
        assertThat(asked.path("code").asString()).isEqualTo("evaluation.already_revealed");

        // La consultation d'une étape ne touche pas les autres.
        JsonNode next = only(send(omar.session(), get(c.evaluations()), null, 200), c.stages().get(1));
        assertThat(next.path("canEvaluate").asBoolean()).isTrue();
    }

    @Test
    void anyoneAskedCanEvaluateTheStageWithoutSeeingTheRest() throws Exception {
        Tenant company = registerCompany("Atlas Demandes");
        Member karim = member(company, "Karim Idrissi", "HIRING_MANAGER");
        Case c = application(company);
        String grid = "/api/v1/offers/" + c.offerId() + "/stages/" + c.stage() + "/scorecard";

        // La grille se règle par étape, par l'équipe de recrutement seulement.
        send(karim.session(), put(grid), body(Map.of("criteria", List.of(Map.of("label", "X", "weight", 1)))), 403);
        send(karim.session(), get(grid), null, 404);
        var twice = send(company, put(grid), body(Map.of("criteria", List.of(Map.of("label", "Java", "weight", 5),
                Map.of("label", "java ", "weight", 1)))), 400);
        assertThat(twice.path("code").asString()).isEqualTo("scorecard.duplicate");
        JsonNode saved = send(company, put(grid), body(Map.of("criteria",
                List.of(Map.of("label", "Spring Boot", "weight", 4), Map.of("label", "Esprit d'équipe", "weight", 2)))),
                200);
        assertThat(saved.path("configured").asBoolean()).isTrue();

        // Sans demande, le manager d'une autre offre ne voit rien de la candidature.
        send(karim.session(), get(c.evaluations()), null, 404);
        send(company, post(c.evaluations() + "/" + c.stage() + "/requests"),
                body(Map.of("userIds", List.of(UUID.randomUUID()))), 400);
        send(company, post(c.evaluations() + "/" + c.stage() + "/requests"),
                body(Map.of("userIds", List.of(karim.id()))), 200);

        JsonNode mail = message(karim.email(), "Votre avis est demandé");
        assertThat(mail.path("Text").asString()).contains("Admin Atlas Demandes", "Salma Bennani",
                "/avis?candidature=" + c.applicationId() + "&etape=" + c.stage());

        JsonNode view = send(karim.session(), get(c.evaluations()), null, 200);
        assertThat(view.path("lastName").asString()).isEqualTo("Bennani");
        assertThat(view.path("stages")).hasSize(1);
        JsonNode stage = view.path("stages").path(0);
        assertThat(stage.path("criteria")).extracting(x -> x.path("label").asString())
                .containsExactly("Spring Boot", "Esprit d'équipe");
        assertThat(stage.path("canReveal").asBoolean()).isFalse();
        send(karim.session(), get("/api/v1/applications/" + c.applicationId()), null, 404);
        send(karim.session(), post(c.evaluations() + "/" + c.stage() + "/reveal"), null, 409);
        send(karim.session(), post(c.evaluations() + "/" + c.stages().get(1) + "/submit"),
                sheet(criteria(stage), scores(3), null, "YES"), 404);

        JsonNode pending = send(karim.session(), get("/api/v1/evaluations/pending"), null, 200);
        assertThat(pending).hasSize(1);
        assertThat(pending.path(0).path("requestedBy").asString()).isEqualTo("Admin Atlas Demandes");
        assertThat(pending.path(0).path("canOpen").asBoolean()).isFalse();

        send(karim.session(), post(c.evaluations() + "/" + c.stage() + "/submit"),
                sheet(criteria(stage), scores(4, 3), "Bon échange", "STRONG_YES"), 200);
        assertThat(send(karim.session(), get("/api/v1/evaluations/pending"), null, 200)).isEmpty();
        // Changer la grille ensuite ne réécrit pas ce qui a été jugé.
        send(company, put(grid), body(Map.of("criteria", List.of(Map.of("label", "Autre", "weight", 1)))), 200);
        JsonNode admin = only(send(company, post(c.evaluations() + "/" + c.stage() + "/reveal"), null, 200),
                c.stage());
        assertThat(admin.path("others").path(0).path("ratings")).extracting(x -> x.path("label").asString())
                .containsExactly("Spring Boot", "Esprit d'équipe");
        assertThat(admin.path("others").path(0).path("score").asDouble()).isEqualTo(3.7);

        // Les évaluations figurent au dossier du candidat, sans le nom de l'évaluateur.
        var file = mvc.perform(as(company, get("/api/v1/candidates/" + c.candidateId() + "/export"))).andReturn()
                .getResponse();
        JsonNode data = read(new String(unzip(file.getContentAsByteArray()).get("donnees.json"),
                StandardCharsets.UTF_8));
        assertThat(data.path("evaluations")).hasSize(1);
        assertThat(data.path("evaluations").path(0).path("commentaire").asString()).isEqualTo("Bon échange");
        assertThat(data.path("evaluations").toString()).doesNotContain("Karim", karim.id().toString());

        // À l'effacement, les textes libres disparaissent et les notes restent.
        send(company, delete("/api/v1/candidates/" + c.candidateId() + "/personal-data"), null, 204);
        Map<String, Object> row = tenantScope.execute(company.companyId(), () -> jdbc
                .sql("select comment, ratings::text as ratings from evaluation where application_id = :id")
                .param("id", UUID.fromString(c.applicationId())).query().singleRow());
        assertThat(row.get("comment")).isNull();
        assertThat(row.get("ratings").toString()).contains("Spring Boot");
        send(company, post(c.evaluations() + "/" + c.stages().get(1) + "/submit"),
                sheet(criteria(stage), scores(3), null, "YES"), 409);
    }

    @Test
    void interviewersAreExpectedAndRemindedAfterTheInterview() throws Exception {
        Tenant company = registerCompany("Atlas Panel");
        Member lina = member(company, "Lina Chraibi", "RECRUITER");
        Case c = application(company);
        String interview = send(company, post("/api/v1/applications/" + c.applicationId() + "/interviews"),
                body(Map.of("participants", List.of(Map.of("userId", lina.id(), "mandatory", true)), "mode",
                        "PHONE", "durationMinutes", 30, "slots",
                        List.of(Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS)))), 201)
                .path("id").asString();

        JsonNode stage = stage(company, c);
        assertThat(stage.path("evaluators")).extracting(x -> x.path("name").asString())
                .containsExactly("Lina Chraibi");
        assertThat(stage.path("evaluators").path(0).path("interviewer").asBoolean()).isTrue();
        // Attendue à cette étape : elle doit d'abord donner son avis.
        send(lina.session(), post(c.evaluations() + "/" + c.stage() + "/reveal"), null, 409);
        assertThat(send(lina.session(), get("/api/v1/evaluations/pending"), null, 200)).isEmpty();

        // Une fois l'entretien passé, l'avis est à rendre.
        tenantScope.run(company.companyId(), () -> jdbc
                .sql("update interview set status = 'CONFIRMED', starts_at = now() - interval '1 hour', "
                        + "ends_at = now() - interval '30 minutes' where id = :id")
                .param("id", UUID.fromString(interview)).update());
        JsonNode pending = send(lina.session(), get("/api/v1/evaluations/pending"), null, 200);
        assertThat(pending).hasSize(1);
        assertThat(pending.path(0).path("stageId").asString()).isEqualTo(c.stage());
        assertThat(pending.path(0).path("interviewAt").asString()).isNotBlank();
        assertThat(pending.path(0).path("canOpen").asBoolean()).isTrue();
    }

    private Case application(Tenant company) throws Exception {
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String email = "salma-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        String offerId = offer.path("id").asString();
        JsonNode card = send(company, get("/api/v1/offers/" + offerId + "/applications"), null, 200)
                .path("applications").path(0);
        List<String> stages = new ArrayList<>();
        send(company, get("/api/v1/offers/" + offerId + "/pipeline"), null, 200)
                .forEach(s -> stages.add(s.path("id").asString()));
        return new Case(offerId, card.path("id").asString(), card.path("candidateId").asString(), email, stages);
    }

    private Member member(Tenant company, String name, String role) throws Exception {
        String email = "membre-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        String id = send(company, post("/api/v1/users"), body(Map.of("email", email, "fullName", name, "role", role,
                "password", "motdepasse-123")), 201).path("id").asString();
        String token = send(null, post("/api/v1/auth/login"),
                body(Map.of("email", email, "password", "motdepasse-123")), 200).path("accessToken").asString();
        return new Member(UUID.fromString(id), name, email,
                new Tenant(company.companyId(), company.slug(), UUID.fromString(id), email, token, null));
    }

    /** L'étape courante de la candidature, vue par cette personne. */
    private JsonNode stage(Tenant viewer, Case c) throws Exception {
        return only(send(viewer, get(c.evaluations()), null, 200), c.stage());
    }

    private static JsonNode only(JsonNode view, String stageId) {
        for (JsonNode stage : view.path("stages")) {
            if (stage.path("stageId").asString().equals(stageId)) {
                return stage;
            }
        }
        throw new AssertionError("Étape absente : " + view);
    }

    private static List<String> criteria(JsonNode stage) {
        List<String> ids = new ArrayList<>();
        stage.path("criteria").forEach(c -> ids.add(c.path("id").asString()));
        return ids;
    }

    private static List<Integer> scores(Integer... scores) {
        return java.util.Arrays.asList(scores);
    }

    /** Corps d'une évaluation : une note par critère, dans l'ordre ; les suivants restent sans note. */
    private String sheet(List<String> criteria, List<Integer> scores, String comment, String recommendation) {
        List<Map<String, Object>> ratings = new ArrayList<>();
        for (int i = 0; i < criteria.size(); i++) {
            Map<String, Object> rating = new LinkedHashMap<>();
            rating.put("criterionId", criteria.get(i));
            rating.put("score", i < scores.size() ? scores.get(i) : null);
            ratings.add(rating);
        }
        Map<String, Object> sheet = new LinkedHashMap<>();
        sheet.put("ratings", ratings);
        sheet.put("comment", comment);
        sheet.put("recommendation", recommendation);
        return body(sheet);
    }

    private String body(Object value) {
        return json.writeValueAsString(value);
    }

    private static Map<String, byte[]> unzip(byte[] archive) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                entries.put(entry.getName(), zip.readAllBytes());
            }
        }
        return entries;
    }
}

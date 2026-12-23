package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ma.talenthub.compliance.domain.PrivacyService;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import ma.talenthub.talent.domain.ReminderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** Étiquettes, viviers et relances (B6). */
class TalentIT extends IntegrationTest {

    @Autowired
    private ReminderService reminders;

    @Autowired
    private PrivacyService privacy;

    @Autowired
    private TenantScope tenantScope;

    @Autowired
    private JdbcClient jdbc;

    private record Applicant(String application, String candidate, String email, String trackingToken) {
    }

    @Test
    void onlyConsentingCandidatesJoinAPoolAndWithdrawalRemovesThem() throws Exception {
        Tenant company = registerCompany("Viviers SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Applicant salma = applicant(company, offer, "Salma", true);
        Applicant youssef = applicant(company, offer, "Youssef", false);

        String pool = send(company, post("/api/v1/pools"),
                "{\"name\":\"Java confirmés\",\"description\":\"À recontacter\"}", 201).path("id").asString();
        assertThat(send(company, post("/api/v1/pools"), "{\"name\":\"java CONFIRMÉS\"}", 409).path("code")
                .asString()).isEqualTo("pool.name_taken");
        JsonNode added = send(company, post("/api/v1/pools/" + pool + "/members"), """
                {"candidateIds":["%s","%s"]}""".formatted(salma.candidate(), youssef.candidate()), 200);
        assertThat(added.path("added").asInt()).isEqualTo(1);
        assertThat(added.path("withoutConsent").toString()).isEqualTo("[\"Youssef Bennani\"]");
        JsonNode member = send(company, get("/api/v1/pools/" + pool + "/members"), null, 200).path("items").path(0);
        assertThat(member.path("name").asString()).isEqualTo("Salma Bennani");
        assertThat(member.path("offerTitle").asString()).isEqualTo("Développeur Java");

        // Demande d'accord : une seule par quinzaine, puis le candidat répond depuis son lien.
        String ask = "/api/v1/candidates/" + youssef.candidate() + "/talent-consent-request";
        send(company, post(ask), null, 204);
        assertThat(send(company, post(ask), null, 409).path("code").asString())
                .isEqualTo("consent.already_requested");
        String token = linkToken(youssef.email(), "Souhaitez-vous que nous gardions votre profil", "/suivi/");
        send(null, post("/api/v1/public/tracking/" + token + "/talent-pool/consent"), null, 204);
        assertThat(talent(company, youssef).path("consented").asBoolean()).isTrue();
        assertThat(send(company, post("/api/v1/pools/" + pool + "/members"), """
                {"candidateIds":["%s","%s"]}""".formatted(salma.candidate(), youssef.candidate()), 200)
                .path("added").asInt()).isEqualTo(1);
        assertThat(send(company, post(ask), null, 409).path("code").asString()).isEqualTo("consent.already_given");

        send(null, post("/api/v1/public/tracking/" + salma.trackingToken() + "/talent-pool/withdraw"), null, 204);
        assertThat(talent(company, salma).path("pools")).isEmpty();
        assertThat(send(company, get("/api/v1/pools/" + pool), null, 200).path("members").asInt()).isEqualTo(1);

        send(company, delete("/api/v1/pools/" + pool), null, 204);
        assertThat(talent(company, youssef).path("pools")).isEmpty();
    }

    @Test
    void agreeingToThePoolRestartsTheRetentionPeriod() throws Exception {
        Tenant company = registerCompany("Conservation Viviers");
        JsonNode offer = publishedOffer(company, "Comptable");
        Applicant salma = applicant(company, offer, "Salma", false);
        applicant(company, offer, "Youssef", false);
        // Deux candidatures de 23 mois, pour une conservation de 24 mois.
        tenantScope.run(company.companyId(), () -> {
            jdbc.sql("update candidate set last_activity_at = now() - interval '23 months'").update();
            jdbc.sql("update job_application set applied_at = now() - interval '23 months'").update();
            jdbc.sql("update application_event set created_at = now() - interval '23 months'").update();
        });
        send(null, post("/api/v1/public/tracking/" + salma.trackingToken() + "/talent-pool/consent"), null, 204);

        int[] erased = new int[1];
        TenantContext.run(company.companyId(),
                () -> erased[0] = privacy.purge(Instant.now().plus(90, ChronoUnit.DAYS)));

        assertThat(erased[0]).isEqualTo(1);
        assertThat(talent(company, salma).path("consented").asBoolean()).isTrue();
    }

    @Test
    void tagsIgnoreCaseAndFollowAMergedProfile() throws Exception {
        Tenant company = registerCompany("Étiquettes SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Applicant salma = applicant(company, offer, "Salma", true);
        Applicant youssef = applicant(company, offer, "Youssef", true);

        JsonNode tags = send(company, put("/api/v1/candidates/" + salma.candidate() + "/tags"),
                "{\"tags\":[\"Java\",\" java \",\"Spring\"]}", 200);
        assertThat(tags.toString()).isEqualTo("[\"Java\",\"Spring\"]");
        assertThat(send(company, post("/api/v1/candidates/tags"), """
                {"candidateIds":["%s","%s"],"tags":["Bilingue","JAVA"]}"""
                .formatted(salma.candidate(), youssef.candidate()), 200).path("updated").asInt()).isEqualTo(2);
        JsonNode counts = send(company, get("/api/v1/tags"), null, 200);
        assertThat(counts).extracting(t -> t.path("label").asString() + ":" + t.path("candidates").asInt())
                .containsExactlyInAnyOrder("Java:2", "Bilingue:2", "Spring:1");
        assertThat(send(company, put("/api/v1/candidates/" + salma.candidate() + "/tags"),
                "{\"tags\":[\"" + "x".repeat(41) + "\"]}", 400).path("code").asString()).isEqualTo("tag.too_long");

        // La base de candidats filtre par étiquette (cumulées) et par vivier (au choix), et le texte libre
        // trouve aussi les étiquettes.
        String pool = send(company, post("/api/v1/pools"), "{\"name\":\"Data\"}", 201).path("id").asString();
        send(company, post("/api/v1/pools/" + pool + "/members"),
                "{\"candidateIds\":[\"%s\"]}".formatted(youssef.candidate()), 200);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(found(company, "tag=Java&tag=Spring")).containsExactly(salma.candidate());
            assertThat(found(company, "pool=" + pool)).containsExactly(youssef.candidate());
            assertThat(found(company, "q=bilingue")).containsExactlyInAnyOrder(salma.candidate(), youssef.candidate());
        });
        JsonNode facets = send(company, get("/api/v1/search/candidates"), null, 200).path("facets");
        assertThat(facets.path("tags")).extracting(f -> f.path("value").asString())
                .containsExactlyInAnyOrder("Java", "Bilingue", "Spring");
        assertThat(facets.path("pools")).extracting(f -> f.path("value").asString()).containsExactly(pool);

        // Fusion : les deux profils ont le même téléphone.
        String duplicates = "/api/v1/applications/" + salma.application() + "/duplicates";
        send(company, post(duplicates + "/" + youssef.candidate() + "/merge"), null, 200);
        assertThat(talent(company, salma).path("tags").toString())
                .isEqualTo("[\"Bilingue\",\"Java\",\"Spring\"]");
    }

    @Test
    void remindersAreSentOnTheirDayAndLeaveTheListOnceDone() throws Exception {
        Tenant company = registerCompany("Relances SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Applicant salma = applicant(company, offer, "Salma", true);
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Casablanca"));
        String path = "/api/v1/candidates/" + salma.candidate() + "/reminders";

        assertThat(send(company, post(path), """
                {"dueOn":"%s","note":"Trop tard"}""".formatted(today.minusDays(1)), 400).path("code").asString())
                .isEqualTo("reminder.past");
        String reminder = send(company, post(path), """
                {"applicationId":"%s","dueOn":"%s","note":"Rappeler au sujet du poste Spring"}"""
                .formatted(salma.application(), today), 201).path("id").asString();

        TenantContext.run(company.companyId(), () -> reminders.notifyDue());
        assertThat(message(company.email(), "Relance à faire : Salma Bennani").path("Text").asString())
                .contains("Rappeler au sujet du poste Spring", "/viviers/relances");
        List<Integer> again = new ArrayList<>();
        TenantContext.run(company.companyId(), () -> again.add(reminders.notifyDue()));
        assertThat(again).containsExactly(0);

        JsonNode mine = send(company, get("/api/v1/reminders?mine=true"), null, 200);
        assertThat(mine).hasSize(1);
        assertThat(mine.path(0).path("offerTitle").asString()).isEqualTo("Développeur Java");
        send(company, post("/api/v1/reminders/" + reminder + "/done"), null, 204);
        assertThat(send(company, get("/api/v1/reminders?mine=false"), null, 200)).isEmpty();
        assertThat(send(company, get(path), null, 200).path(0).path("done").asBoolean()).isTrue();
    }

    private List<String> found(Tenant company, String query) throws Exception {
        return send(company, get("/api/v1/search/candidates?" + query), null, 200).path("results").values().stream()
                .map(r -> r.path("candidateId").asString())
                .toList();
    }

    private JsonNode talent(Tenant company, Applicant applicant) throws Exception {
        return send(company, get("/api/v1/candidates/" + applicant.candidate() + "/talent"), null, 200);
    }

    /** Candidature déposée ; les fiches partagent le même téléphone, pour pouvoir les fusionner. */
    private Applicant applicant(Tenant company, JsonNode offer, String firstName, boolean talentPool)
            throws Exception {
        String email = firstName.toLowerCase() + "-" + company.companyId().toString().substring(24) + "@exemple.ma";
        var form = form(offer, firstName, email, "yes");
        form.put("talentPool", talentPool);
        byte[] cv = (new String(PDF, java.nio.charset.StandardCharsets.ISO_8859_1) + "\n%" + firstName)
                .getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, cv).getStatus()).isEqualTo(202);
        JsonNode card = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").values().stream()
                .filter(c -> c.path("email").asString().equals(email))
                .findFirst()
                .orElseThrow();
        JsonNode detail = send(company, get("/api/v1/applications/" + card.path("id").asString()), null, 200);
        Matcher matcher = Pattern.compile("/suivi/([A-Za-z0-9._-]+)").matcher(detail.path("messages").toString());
        assertThat(matcher.find()).isTrue();
        return new Applicant(card.path("id").asString(), card.path("candidateId").asString(), email, matcher.group(1));
    }
}

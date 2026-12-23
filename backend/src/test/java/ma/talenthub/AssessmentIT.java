package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** Tests en ligne : QCM, code, questions ouvertes, minuteur, correction (D5). */
class AssessmentIT extends IntegrationTest {

    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;

    private static final String TEST = """
            {"title":"Java, les bases","instructions":"Répondez sans aide.","language":"fr","durationMinutes":20,
             "passScore":60,"questions":[
              {"id":"q1","type":"SINGLE_CHOICE","prompt":"Quel mot-clé crée une constante ?","points":2,
               "options":[{"id":"a","label":"final","correct":true},{"id":"b","label":"static","correct":false}]},
              {"id":"q2","type":"MULTIPLE_CHOICE","prompt":"Quelles sont des collections ?","points":2,
               "options":[{"id":"a","label":"List","correct":true},{"id":"b","label":"Set","correct":true},
                          {"id":"c","label":"String","correct":false}]},
              {"id":"q3","type":"CODE","prompt":"Écrivez une méthode qui inverse une chaîne.","points":6,
               "codeLanguage":"Java","starterCode":"String reverse(String s) {\\n}"}]}""";

    @Test
    void theCandidateTakesTheTestAndAGoodMarkMovesThemForward() throws Exception {
        Tenant company = registerCompany("Atlas Tests");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String test = send(company, post("/api/v1/assessments"), TEST, 201).path("id").asString();
        assertThat(send(company, get("/api/v1/assessments"), null, 200).path(0).path("totalPoints").asInt())
                .isEqualTo(10);
        List<String> stages = configureTestStage(company, offer, test);

        String email = email("salma");
        String application = applicant(company, offer, "Salma", email);
        send(company, post("/api/v1/applications/move"),
                "{\"ids\":[\"%s\"],\"stageId\":\"%s\"}".formatted(application, stages.get(2)), 200);

        // L'arrivée à l'étape envoie le test ; le lien reste masqué pour l'équipe.
        String token = linkToken(email, "Un test pour le poste", "/test/");
        JsonNode detail = send(company, get("/api/v1/applications/" + application), null, 200);
        assertThat(detail.path("messages").toString()).contains("••••••").doesNotContain(token);
        String session = send(company, get("/api/v1/applications/" + application + "/assessments"), null, 200)
                .path(0).path("id").asString();

        String taking = "/api/v1/public/tests/" + token;
        JsonNode before = send(null, get(taking), null, 200);
        assertThat(before.path("status").asString()).isEqualTo("SENT");
        assertThat(before.path("questionCount").asInt()).isEqualTo(3);
        assertThat(before.path("questions")).isEmpty();
        assertThat(send(null, put(taking + "/answers"), answers("\"q1\":{\"choices\":[\"a\"]}"), 409)
                .path("code").asString()).isEqualTo("assessment.time_over");

        JsonNode started = send(null, post(taking + "/start"), null, 200);
        assertThat(started.path("status").asString()).isEqualTo("STARTED");
        assertThat(started.path("questions")).hasSize(3);
        assertThat(started.toString()).doesNotContain("correct");
        // Relancer la page ne relance pas le temps.
        assertThat(send(null, post(taking + "/start"), null, 200).path("dueAt")).isEqualTo(started.path("dueAt"));

        send(null, put(taking + "/answers"), answers("\"q1\":{\"choices\":[\"a\"]}"), 204);
        send(null, put(taking + "/answers"), answers("\"q1\":{\"choices\":[\"a\",\"b\"]}"), 400);
        assertThat(send(null, get(taking), null, 200).path("answers").path("q1").path("choices").path(0)
                .asString()).isEqualTo("a");
        send(null, post(taking + "/submit"), answers("""
                "q2":{"choices":["a"]},"q3":{"text":"return new StringBuilder(s).reverse().toString();"}"""), 204);
        send(null, post(taking + "/submit"), answers(""), 204);
        send(null, put(taking + "/answers"), answers("\"q1\":{\"choices\":[\"b\"]}"), 409);

        JsonNode submitted = send(company, get("/api/v1/assessment-sessions/" + session), null, 200);
        assertThat(submitted.path("summary").path("status").asString()).isEqualTo("SUBMITTED");
        assertThat(submitted.path("grades").path("q1").path("points").decimalValue()).isEqualByComparingTo("2");
        assertThat(submitted.path("grades").path("q2").path("points").decimalValue()).isEqualByComparingTo("1");
        assertThat(submitted.path("grades").has("q3")).isFalse();
        assertThat(send(company, get("/api/v1/assessment-sessions/to-grade"), null, 200))
                .extracting(t -> t.path("sessionId").asString()).containsExactly(session);
        assertThat(message(company.email(), "Copie à corriger").path("Text").asString())
                .contains("Salma", "Java, les bases", "onglet=evaluations");
        String grades = "/api/v1/assessment-sessions/" + session + "/grades";
        send(company, put(grades), "{\"grades\":[{\"questionId\":\"q3\",\"points\":7}]}", 400);

        JsonNode graded = send(company, put(grades), """
                {"grades":[{"questionId":"q3","points":5,"comment":"Correct et lisible."}],"comment":"Bien."}""", 200);
        assertThat(graded.path("summary").path("status").asString()).isEqualTo("GRADED");
        assertThat(graded.path("summary").path("score").asInt()).isEqualTo(80);
        assertThat(graded.path("summary").path("passed").asBoolean()).isTrue();
        // Réussi : la candidature avance à l'étape suivante, l'entretien.
        JsonNode after = send(company, get("/api/v1/applications/" + application), null, 200);
        assertThat(after.path("stageId").asString()).isEqualTo(stages.get(3));
        assertThat(after.path("events")).extracting(e -> e.path("type").asString())
                .contains("ASSESSMENT_SENT", "ASSESSMENT_SUBMITTED", "ASSESSMENT_GRADED");

        // Le candidat voit que sa copie est remise, sans la note.
        String tracking = linkToken(email, "Votre candidature au poste", "/suivi/");
        JsonNode list = send(null, get("/api/v1/public/tracking/" + tracking + "/assessments"), null, 200);
        assertThat(list.path(0).path("status").asString()).isEqualTo("GRADED");
        assertThat(list.path(0).path("url").isNull()).isTrue();
        assertThat(list.path(0).has("score")).isFalse();
        assertThat(list.path(0).has("passed")).isFalse();
    }

    @Test
    void theServerKeepsTheTimeAndClosesWhatIsLeft() throws Exception {
        Tenant company = registerCompany("Atlas Minuteur");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String test = send(company, post("/api/v1/assessments"), TEST, 201).path("id").asString();
        String email = email("yassine");
        String application = applicant(company, offer, "Yassine", email);
        String sessions = "/api/v1/applications/" + application + "/assessments";

        JsonNode sent = send(company, post(sessions),
                "{\"assessmentId\":\"%s\",\"extraTimePercent\":25}".formatted(test), 201);
        assertThat(sent.path("durationMinutes").asInt()).isEqualTo(25);
        assertThat(send(company, post(sessions), "{\"assessmentId\":\"%s\"}".formatted(test), 409).path("code")
                .asString()).isEqualTo("assessment.already_sent");
        String taking = "/api/v1/public/tests/" + linkToken(email, "Un test pour le poste", "/test/");
        send(null, post(taking + "/start"), null, 200);
        send(null, put(taking + "/answers"), answers("""
                "q1":{"choices":["a"]},"q3":{"text":"return s;"}"""), 204);

        // Le temps passe : la tâche d'échéance remet la copie avec ce qui a été enregistré.
        update(company, "update assessment_session set due_at = now() - interval '1 minute'");
        update(company, "update background_job set run_after = now() where type = 'assessment.deadline' "
                + "and status = 'PENDING' and tenant_id = '" + company.companyId() + "'");
        String session = sent.path("id").asString();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(
                send(company, get(sessions), null, 200).path(0).path("status").asString()).isEqualTo("SUBMITTED"));
        send(null, put(taking + "/answers"), answers("\"q2\":{\"choices\":[\"a\",\"b\"]}"), 409);
        JsonNode copy = send(company, get("/api/v1/assessment-sessions/" + session), null, 200);
        assertThat(copy.path("answers").path("q1").path("choices").path(0).asString()).isEqualTo("a");
        assertThat(copy.path("answers").has("q2")).isFalse();
        // La question à choix restée vide vaut zéro ; le code attend son correcteur.
        assertThat(copy.path("grades").path("q2").path("points").decimalValue()).isEqualByComparingTo("0");
        assertThat(copy.path("grades").has("q3")).isFalse();
        assertThat(copy.path("summary").path("score").isNull()).isTrue();

        // Un envoi resté sans suite expire, et peut être renvoyé.
        send(company, post(sessions), "{\"assessmentId\":\"%s\"}".formatted(test), 201);
        update(company, "update assessment_session set expires_at = now() - interval '1 minute' "
                + "where status = 'SENT'");
        assertThat(send(company, get(sessions), null, 200).path(0).path("status").asString()).isEqualTo("EXPIRED");
        JsonNode again = send(company, post(sessions), "{\"assessmentId\":\"%s\"}".formatted(test), 201);
        assertThat(again.path("status").asString()).isEqualTo("SENT");

        // Candidature refusée : le test ouvert s'arrête.
        List<String> links = new ArrayList<>();
        links.add(linkToken(email, "Un test pour le poste", "/test/"));
        send(company, post("/api/v1/applications/reject"),
                "{\"ids\":[\"%s\"],\"reason\":\"OTHER\",\"sendEmail\":false}".formatted(application), 200);
        assertThat(send(company, get(sessions), null, 200).path(0).path("status").asString()).isEqualTo("CANCELLED");

        // Les réponses sont dans l'export du candidat, puis disparaissent avec ses données.
        String candidate = send(company, get("/api/v1/applications/" + application), null, 200)
                .path("candidate").path("id").asString();
        byte[] export = mvc.perform(as(company, get("/api/v1/candidates/" + candidate + "/export")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(data(export).path("tests").toString()).contains("Java, les bases", "final");
        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        JsonNode erased = send(company, get("/api/v1/assessment-sessions/" + session), null, 200);
        assertThat(erased.path("answers")).isEmpty();
        assertThat(erased.path("candidateName").asString()).isEmpty();
    }

    @Test
    void anArchivedTestLeavesTheLibraryAndInvalidQuestionsAreRefused() throws Exception {
        Tenant company = registerCompany("Atlas Bibliothèque");
        String invalid = """
                {"title":"Raté","language":"fr","durationMinutes":10,"questions":[
                  {"type":"SINGLE_CHOICE","prompt":"?","points":1,
                   "options":[{"label":"Oui","correct":true},{"label":"Non","correct":true}]}]}""";
        assertThat(send(company, post("/api/v1/assessments"), invalid, 400).path("code").asString())
                .isEqualTo("assessment.invalid_question");
        String test = send(company, post("/api/v1/assessments"), TEST, 201).path("id").asString();
        send(company, delete("/api/v1/assessments/" + test), null, 204);
        assertThat(send(company, get("/api/v1/assessments"), null, 200)).isEmpty();
        send(company, get("/api/v1/assessments/" + test), null, 404);

        // Une étape ne peut pas envoyer un test retiré, ni avancer sans seuil de réussite.
        JsonNode offer = publishedOffer(company, "Analyste");
        ArrayNode stages = (ArrayNode) send(company, get("/api/v1/offers/" + offer.path("id").asString()
                + "/pipeline"), null, 200);
        ((ObjectNode) stages.get(2)).put("assessmentId", test);
        assertThat(send(company, put("/api/v1/offers/" + offer.path("id").asString() + "/pipeline"),
                json.writeValueAsString(Map.of("stages", stages)), 400).path("code").asString())
                .isEqualTo("assessment.not_found");

        // Retirer un test le détache des étapes qui l'envoyaient.
        String used = send(company, post("/api/v1/assessments"), TEST, 201).path("id").asString();
        configureTestStage(company, offer, used);
        send(company, delete("/api/v1/assessments/" + used), null, 204);
        JsonNode after = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/pipeline"), null, 200);
        assertThat(after.path(2).path("assessmentId").isNull()).isTrue();
        assertThat(after.path(2).path("autoAdvance").asString()).isEqualTo("NONE");
    }

    /** Étape « Test » du pipeline : envoie le test, puis fait avancer après réussite. */
    private List<String> configureTestStage(Tenant company, JsonNode offer, String test) throws Exception {
        String path = "/api/v1/offers/" + offer.path("id").asString() + "/pipeline";
        ArrayNode stages = (ArrayNode) send(company, get(path), null, 200);
        ObjectNode step = (ObjectNode) stages.get(2);
        assertThat(step.path("kind").asString()).isEqualTo("TEST");
        step.put("assessmentId", test);
        step.put("autoAdvance", "TEST_PASSED");
        JsonNode saved = send(company, put(path), json.writeValueAsString(Map.of("stages", stages)), 200);
        List<String> ids = new ArrayList<>();
        saved.forEach(s -> ids.add(s.path("id").asString()));
        return ids;
    }

    private String applicant(Tenant company, JsonNode offer, String name, String email) throws Exception {
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, name, email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0).path("id").asString();
    }

    private void update(Tenant company, String sql) {
        tenantScope.run(company.companyId(), () -> jdbc.sql(sql).update());
    }

    private static String answers(String content) {
        return "{\"answers\":{" + content + "}}";
    }

    private JsonNode data(byte[] archive) throws Exception {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("donnees.json")) {
                    return read(new String(zip.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        }
        throw new AssertionError("donnees.json absent");
    }

    private static String email(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
    }
}

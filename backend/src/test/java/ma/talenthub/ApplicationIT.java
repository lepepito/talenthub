package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.domain.ApplicationService;
import ma.talenthub.applications.domain.JobApplication;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Parcours de candidature : dépôt, suivi, doublons, critères éliminatoires, pipeline. */
class ApplicationIT extends IntegrationTest {

    @Test
    void aCandidateAppliesFollowsAndWithdraws() throws Exception {
        Tenant company = registerCompany("Suivi SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String slug = offer.path("slug").asString();

        var incomplete = form(offer, "Salma", "salma.suivi@exemple.ma", "yes");
        incomplete.put("consent", false);
        assertThat(apply(company.slug(), slug, incomplete, PDF).getContentAsString())
                .contains("application.consent_required");
        incomplete.put("consent", true);
        incomplete.put("answers", Map.of());
        assertThat(apply(company.slug(), slug, incomplete, PDF).getContentAsString())
                .contains("application.answer_required");
        assertThat(apply(company.slug(), slug, form(offer, "Salma", "salma.suivi@exemple.ma", "yes"),
                "texte".getBytes(StandardCharsets.UTF_8)).getContentAsString()).contains("upload.unsupported_type");
        assertThat(applications(company, offer)).isEmpty();

        assertThat(apply(company.slug(), slug, form(offer, "Salma", "salma.suivi@exemple.ma", "yes"), PDF)
                .getStatus()).isEqualTo(202);
        JsonNode card = applications(company, offer).getFirst();
        assertThat(card.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(card.path("knockoutStatus").asString()).isEqualTo("PASSED");

        JsonNode detail = detail(company, card);
        assertThat(detail.path("consents").path(0).path("purpose").asString()).isEqualTo("APPLICATION");
        assertThat(detail.path("candidate").path("phone").asString()).isEqualTo("06 12 34 56 78");
        assertThat(detail.path("events").path(0).path("type").asString()).isEqualTo("RECEIVED");

        // Le CV se télécharge par un lien signé de courte durée.
        String documentId = detail.path("cvDocumentId").asString();
        String url = send(company, get("/api/v1/applications/" + card.path("id").asString() + "/documents/"
                + documentId + "/link"), null, 200).path("url").asString();
        var file = mvc.perform(get(url)).andReturn().getResponse();
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(file.getContentAsByteArray()).isEqualTo(PDF);
        assertThat(mvc.perform(get(url + "x")).andReturn().getResponse().getStatus()).isEqualTo(404);

        // Le lien de suivi part par e-mail ; il suffit pour suivre et retirer la candidature.
        String token = trackingToken(detail);
        JsonNode tracking = send(null, get("/api/v1/public/tracking/" + token), null, 200);
        assertThat(tracking.path("status").asString()).isEqualTo("RECEIVED");
        assertThat(tracking.path("offerTitle").asString()).isEqualTo("Développeur Java");
        assertThat(tracking.toString()).doesNotContain("Tri", "Préqualification", documentId);
        send(null, get("/api/v1/public/tracking/" + token.substring(0, token.length() - 2) + "AA"), null, 404);

        send(null, post("/api/v1/public/tracking/" + token + "/withdraw"), null, 204);
        assertThat(send(null, get("/api/v1/public/tracking/" + token), null, 200).path("status").asString())
                .isEqualTo("WITHDRAWN");
        send(null, post("/api/v1/public/tracking/" + token + "/withdraw"), null, 409);
    }

    @Autowired
    private Applications applications;

    @Autowired
    private ApplicationService recruiting;

    @Autowired
    private TransactionTemplate transaction;

    @PersistenceContext
    private EntityManager entities;

    @Test
    void aScoreComputedMeanwhileDoesNotFailTheRecruitersMove() throws Exception {
        Tenant company = registerCompany("Concurrence");
        JsonNode offer = publishedOffer(company, "Testeur");
        apply(company.slug(), offer.path("slug").asString(), form(offer, "Nada", "nada@exemple.ma", "yes"), PDF);
        UUID id = UUID.fromString(applications(company, offer).getFirst().path("id").asString());
        UUID next = UUID.fromString(send(company,
                get("/api/v1/offers/" + offer.path("id").asString() + "/pipeline"), null, 200)
                .path(1).path("id").asString());
        CurrentUser admin = new CurrentUser(company.adminId(), company.companyId(), Role.COMPANY_ADMIN, "Admin");
        TransactionTemplate background = new TransactionTemplate(transaction.getTransactionManager());
        background.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        TenantContext.run(company.companyId(), () -> transaction.executeWithoutResult(status -> {
            // Le recruteur a lu la candidature, puis le calcul du score se termine avant qu'il ne valide.
            entities.find(JobApplication.class, id);
            background.executeWithoutResult(other -> applications.applyScore(id, 88, List.of()));
            assertThat(recruiting.move(List.of(id), next, admin).updated()).isEqualTo(1);
        }));

        JsonNode moved = applications(company, offer).getFirst();
        assertThat(moved.path("stageId").asString()).isEqualTo(next.toString());
        assertThat(moved.path("score").asInt()).isEqualTo(88);
    }

    @Test
    void applyingTwiceDoesNotCreateADuplicate() throws Exception {
        Tenant company = registerCompany("Doublons");
        JsonNode offer = publishedOffer(company, "Comptable");
        String slug = offer.path("slug").asString();

        var first = apply(company.slug(), slug, form(offer, "Imane", "imane.double@exemple.ma", "yes"), PDF);
        var second = apply(company.slug(), slug, form(offer, "Imane", " IMANE.Double@exemple.ma ", "yes"), PDF);
        // La réponse ne révèle pas si cette adresse avait déjà postulé.
        assertThat(second.getStatus()).isEqualTo(first.getStatus()).isEqualTo(202);
        assertThat(second.getContentAsString()).isEqualTo(first.getContentAsString());

        assertThat(applications(company, offer)).hasSize(1);
        JsonNode detail = detail(company, applications(company, offer).getFirst());
        assertThat(detail.path("events").path(0).path("type").asString()).isEqualTo("DUPLICATE_ATTEMPT");
        assertThat(detail.path("messages").toString()).contains("application-duplicate");

        // Même personne sur une autre offre : une seule fiche, deux candidatures liées.
        JsonNode other = publishedOffer(company, "Contrôleur de gestion");
        apply(company.slug(), other.path("slug").asString(), form(other, "Imane", "imane.double@exemple.ma", "yes"),
                PDF);
        assertThat(detail(company, applications(company, other).getFirst()).path("otherApplications").path(0)
                .path("offerTitle").asString()).isEqualTo("Comptable");
    }

    @Test
    void eliminatoryAnswersWaitForTheRecruiter() throws Exception {
        Tenant company = registerCompany("Criteres");
        JsonNode offer = publishedOffer(company, "Technicien");
        String slug = offer.path("slug").asString();
        apply(company.slug(), slug, form(offer, "Ali", "ali.ko@exemple.ma", "no"), PDF);
        JsonNode card = applications(company, offer).getFirst();
        // Jamais de refus automatique : la candidature reste en cours, à valider.
        assertThat(card.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(card.path("knockoutStatus").asString()).isEqualTo("TO_REVIEW");
        assertThat(detail(company, card).path("knockoutReasons").path(0).path("answer").asString()).isEqualTo("no");

        String id = card.path("id").asString();
        send(company, post("/api/v1/applications/reject"),
                "{\"ids\":[\"%s\"],\"reason\":\"KNOCKOUT\",\"sendEmail\":true}".formatted(id), 200);
        JsonNode rejected = detail(company, card);
        assertThat(rejected.path("status").asString()).isEqualTo("REJECTED");
        assertThat(rejected.path("knockoutStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(rejected.path("messages").toString()).contains("application-rejected");

        send(company, post("/api/v1/applications/" + id + "/reopen"), null, 204);
        send(company, post("/api/v1/applications/" + id + "/keep"), null, 204);
        send(company, post("/api/v1/applications/" + id + "/keep"), null, 409);
        assertThat(detail(company, card).path("knockoutStatus").asString()).isEqualTo("OVERRIDDEN");

        JsonNode stages = detail(company, card).path("stages");
        String hired = stages.path(stages.size() - 1).path("id").asString();
        JsonNode moved = send(company, post("/api/v1/applications/move"),
                "{\"ids\":[\"%s\"],\"stageId\":\"%s\"}".formatted(id, hired), 200);
        assertThat(moved.path("updated").asInt()).isEqualTo(1);
        assertThat(detail(company, card).path("status").asString()).isEqualTo("HIRED");
        assertThat(send(company, get("/api/v1/applications/counts?offerIds=" + offer.path("id").asString()), null, 200)
                .path(0).path("hired").asInt()).isEqualTo(1);
    }

    @Test
    void pipelineRulesApplyAndStagesInUseStay() throws Exception {
        Tenant company = registerCompany("Pipelines");
        JsonNode offer = publishedOffer(company, "Vendeur");
        String pipeline = "/api/v1/offers/" + offer.path("id").asString() + "/pipeline";
        JsonNode stages = send(company, get(pipeline), null, 200);
        assertThat(stages.size()).isEqualTo(6);
        assertThat(stages.path(0).path("name").asString()).isEqualTo("Tri");

        // Règle : un candidat sans réponse éliminatoire passe directement à l'étape suivante.
        List<String> entries = new ArrayList<>();
        for (int i = 0; i < stages.size(); i++) {
            JsonNode s = stages.path(i);
            entries.add("{\"id\":\"%s\",\"name\":\"%s\",\"kind\":\"%s\",\"autoAdvance\":\"%s\"}".formatted(
                    s.path("id").asString(), s.path("name").asString(), s.path("kind").asString(),
                    i == 0 ? "KNOCKOUT_PASSED" : "NONE"));
        }
        send(company, put(pipeline), "{\"stages\":[" + String.join(",", entries) + "]}", 200);
        apply(company.slug(), offer.path("slug").asString(), form(offer, "Hind", "hind.auto@exemple.ma", "yes"), PDF);
        assertThat(applications(company, offer).getFirst().path("stageId").asString())
                .isEqualTo(stages.path(1).path("id").asString());

        List<String> withoutCurrent = new ArrayList<>(entries);
        withoutCurrent.remove(1);
        send(company, put(pipeline), "{\"stages\":[" + String.join(",", withoutCurrent) + "]}", 409);
        List<String> hiredFirst = new ArrayList<>(entries);
        hiredFirst.addFirst(hiredFirst.removeLast());
        assertThat(send(company, put(pipeline), "{\"stages\":[" + String.join(",", hiredFirst) + "]}", 400)
                .path("code").asString()).isEqualTo("pipeline.hired_last");

        // La copie d'une offre reprend son pipeline et ses règles.
        JsonNode copy = send(company, post("/api/v1/offers/" + offer.path("id").asString() + "/duplicate"), null, 201);
        assertThat(send(company, get("/api/v1/offers/" + copy.path("id").asString() + "/pipeline"), null, 200)
                .path(0).path("autoAdvance").asString()).isEqualTo("KNOCKOUT_PASSED");
    }

    @Test
    void hiringManagersOnlySeeTheirOwnOffers() throws Exception {
        Tenant company = registerCompany("Responsables");
        String email = "responsable." + company.slug() + "@exemple.ma";
        String managerId = send(company, post("/api/v1/users"), """
                {"email":"%s","fullName":"Nadia Responsable","role":"HIRING_MANAGER",
                 "password":"motdepasse-123"}""".formatted(email), 201).path("id").asString();
        JsonNode session = send(null, post("/api/v1/auth/login"),
                "{\"email\":\"%s\",\"password\":\"motdepasse-123\"}".formatted(email), 200);
        Tenant manager = new Tenant(company.companyId(), company.slug(), company.adminId(), email,
                session.path("accessToken").asString(), "");

        JsonNode mine = publishedOffer(company, "Chef de projet");
        send(company, put("/api/v1/offers/" + mine.path("id").asString()), """
                {"title":"Chef de projet","description":"D","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI","managerId":"%s"}""".formatted(managerId), 200);
        JsonNode other = publishedOffer(company, "Assistant");
        apply(company.slug(), other.path("slug").asString(), form(other, "Omar", "omar.rh@exemple.ma", "yes"), PDF);
        String otherApplication = applications(company, other).getFirst().path("id").asString();

        send(manager, get("/api/v1/offers/" + mine.path("id").asString() + "/applications"), null, 200);
        send(manager, get("/api/v1/offers/" + other.path("id").asString() + "/applications"), null, 404);
        send(manager, get("/api/v1/applications/" + otherApplication), null, 404);
        send(manager, post("/api/v1/applications/reject"),
                "{\"ids\":[\"%s\"],\"reason\":\"OTHER\",\"sendEmail\":false}".formatted(otherApplication), 403);
    }

    @Test
    void recruitersAddCandidatesAndDraftsWithCandidatesStay() throws Exception {
        Tenant company = registerCompany("Ajouts");
        JsonNode draft = send(company, post("/api/v1/offers"), """
                {"title":"Stage","description":"D","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"INTERNSHIP"}""", 201);
        String applications = "/api/v1/offers/" + draft.path("id").asString() + "/applications";
        MockMultipartFile manual = new MockMultipartFile("application", "", "application/json", """
                {"firstName":"Youssef","lastName":"Alaoui","source":"REFERRAL","sourceDetail":"Ancien stagiaire",
                 "sendEmail":false}""".getBytes(StandardCharsets.UTF_8));
        var created = mvc.perform(as(company, multipart(applications).file(manual))).andReturn().getResponse();
        assertThat(created.getStatus()).isEqualTo(201);
        assertThat(send(company, get(applications), null, 200).path("applications").path(0).path("source").asString())
                .isEqualTo("REFERRAL");

        assertThat(send(company, delete("/api/v1/offers/" + draft.path("id").asString()), null, 409)
                .path("code").asString()).isEqualTo("offer.has_applications");
    }

    private List<JsonNode> applications(Tenant company, JsonNode offer) throws Exception {
        List<JsonNode> result = new ArrayList<>();
        send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").forEach(result::add);
        return result;
    }

    private JsonNode detail(Tenant company, JsonNode card) throws Exception {
        return send(company, get("/api/v1/applications/" + card.path("id").asString()), null, 200);
    }

    /** Le jeton figure dans l'accusé de réception envoyé au candidat. */
    private static String trackingToken(JsonNode detail) {
        Matcher matcher = Pattern.compile("/suivi/([A-Za-z0-9._-]+)").matcher(detail.path("messages").toString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}

package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

/** Circuit de validation d'une offre avant publication (A2). */
class ApprovalIT extends IntegrationTest {

    private record Member(String id, String email, Tenant session) {
    }

    @Test
    void anOfferIsPublishedOnceEveryStepHasApprovedIt() throws Exception {
        Tenant company = registerCompany("Validation SARL");
        Member finance = member(company, "Salwa Finance", "HIRING_MANAGER");
        Member direction = member(company, "Rachid Direction", "COMPANY_ADMIN");
        String offer = draft(company, "Comptable").path("id").asString();
        circuit(company, Map.of("name", "Budget", "approverId", finance.id()),
                Map.of("name", "Direction", "approverId", direction.id()));
        String publish = "/api/v1/offers/" + offer + "/publish";
        assertThat(send(company, post(publish), null, 409).path("code").asString())
                .isEqualTo("offer.approval_required");

        String request = "/api/v1/offers/" + offer + "/approval";
        String approval = send(company, post(request), "{\"note\":\"Remplacement\",\"budget\":180000}", 201)
                .path("id").asString();
        assertThat(message(finance.email(), "Validation demandée").path("Text").asString())
                .contains("Budget", "/validations/" + approval);
        send(company, post(request), "{}", 409);

        // L'ordre compte : la direction n'a pas encore la main.
        String decision = "/api/v1/approvals/" + approval + "/decision";
        assertThat(send(direction.session(), post(decision), "{\"approve\":true}", 403).path("code").asString())
                .isEqualTo("approval.not_yours");
        // Le responsable financier voit la demande, pas l'offre qui ne lui est pas confiée.
        assertThat(send(finance.session(), get("/api/v1/approvals"), null, 200))
                .extracting(p -> p.path("id").asString()).containsExactly(approval);
        send(finance.session(), get("/api/v1/offers/" + offer), null, 404);
        JsonNode seen = send(finance.session(), get("/api/v1/approvals/" + approval), null, 200);
        assertThat(seen.path("offer").path("title").asString()).isEqualTo("Comptable");
        assertThat(seen.path("approval").path("budget").asInt()).isEqualTo(180000);
        assertThat(seen.path("approval").path("canDecide").asBoolean()).isTrue();

        send(finance.session(), post(decision), "{\"approve\":true,\"comment\":\"Budget disponible\"}", 200);
        send(company, post(publish), null, 409);
        assertThat(message(direction.email(), "Validation demandée")).isNotNull();
        JsonNode done = send(direction.session(), post(decision), "{\"approve\":true}", 200);
        assertThat(done.path("status").asString()).isEqualTo("APPROVED");
        send(direction.session(), post(decision), "{\"approve\":true}", 409);
        assertThat(message(company.email(), "Offre validée").path("Text").asString()).contains("/offres/" + offer);
        send(company, post(publish), null, 200);
    }

    @Test
    void aRefusalOrAChangeOfThePositionRequiresANewRequest() throws Exception {
        Tenant company = registerCompany("Refus SARL");
        Member recruiter = member(company, "Omar Recruteur", "RECRUITER");
        String offer = draft(company, "Technicien").path("id").asString();
        circuit(company, Map.of("name", "Accord", "approverId", company.adminId().toString()));
        String request = "/api/v1/offers/" + offer + "/approval";

        String first = send(recruiter.session(), post(request), "{}", 201).path("id").asString();
        String decision = "/api/v1/approvals/" + first + "/decision";
        assertThat(send(company, post(decision), "{\"approve\":false}", 400).path("code").asString())
                .isEqualTo("approval.comment_required");
        send(company, post(decision), "{\"approve\":false,\"comment\":\"Pas de budget cette année\"}", 200);
        assertThat(message(recruiter.email(), "Offre refusée").path("Text").asString())
                .contains("Pas de budget cette année", "Accord");

        // Modifier la rémunération pendant une demande l'annule.
        send(recruiter.session(), post(request), "{}", 201);
        change(company, offer, view -> view.put("salaryMax", 9000), 200);
        JsonNode state = send(company, get(request), null, 200);
        assertThat(state.path("approval").path("status").asString()).isEqualTo("CANCELLED");
        assertThat(state.path("approval").path("offerChanged").asBoolean()).isTrue();

        String second = send(recruiter.session(), post(request), "{}", 201).path("id").asString();
        send(company, post("/api/v1/approvals/" + second + "/decision"), "{\"approve\":true}", 200);
        send(company, post("/api/v1/offers/" + offer + "/publish"), null, 200);

        // Publiée et validée : le texte reste modifiable, pas la rémunération.
        change(company, offer, view -> view.put("description", "Nouvelle description"), 200);
        assertThat(change(company, offer, view -> view.put("salaryMax", 12000), 409).path("code").asString())
                .isEqualTo("offer.approval_locked");
        send(company, post("/api/v1/offers/" + offer + "/close"), null, 200);
        change(company, offer, view -> view.put("salaryMax", 12000), 200);
        assertThat(send(company, get(request), null, 200).path("outdated").asBoolean()).isTrue();
        send(company, post("/api/v1/offers/" + offer + "/publish"), null, 409);
    }

    private void circuit(Tenant company, Map<?, ?>... steps) throws Exception {
        send(company, put("/api/v1/offer-approval-rules"),
                json.writeValueAsString(Map.of("steps", List.of(steps))), 200);
    }

    private JsonNode draft(Tenant company, String title) throws Exception {
        return send(company, post("/api/v1/offers"), """
                {"title":"%s","description":"Description","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI","salaryMin":6000,"salaryMax":8000}""".formatted(title), 201);
    }

    private interface Edit {
        void apply(ObjectNode offer);
    }

    private JsonNode change(Tenant company, String offer, Edit edit, int status) throws Exception {
        ObjectNode view = (ObjectNode) send(company, get("/api/v1/offers/" + offer), null, 200);
        edit.apply(view);
        return send(company, put("/api/v1/offers/" + offer), json.writeValueAsString(view), status);
    }

    private Member member(Tenant company, String name, String role) throws Exception {
        String email = "valid-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        String id = send(company, post("/api/v1/users"), json.writeValueAsString(Map.of("email", email,
                "fullName", name, "role", role, "password", "motdepasse-123")), 201).path("id").asString();
        String token = send(null, post("/api/v1/auth/login"),
                json.writeValueAsString(Map.of("email", email, "password", "motdepasse-123")), 200)
                .path("accessToken").asString();
        return new Member(id, email,
                new Tenant(company.companyId(), company.slug(), UUID.fromString(id), email, token, null));
    }
}

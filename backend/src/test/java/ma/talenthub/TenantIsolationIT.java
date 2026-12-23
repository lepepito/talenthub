package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import ma.talenthub.billing.domain.SubscriptionService;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Règle non négociable du cahier des charges : « les données d'une entreprise ne sont jamais
 * accessibles à une autre », vérifiée sur chaque point d'entrée.
 *
 * <p>Ce test appelle chaque route de l'API avec le jeton de l'entreprise A en visant les données de
 * l'entreprise B. Toute nouvelle route doit être déclarée ici, sinon le test échoue.
 */
class TenantIsolationIT extends IntegrationTest {

    /** Routes sans jeton (inscription, connexion) : elles ne lisent aucune donnée d'une entreprise. */
    private static final Set<String> ANONYMOUS = Set.of(
            "POST /api/v1/auth/register", "POST /api/v1/auth/login", "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout");

    /** Site carrière, public par nature : ce qu'il montre est vérifié par {@link #careerSiteShowsOnlyPublishedOffers}. */
    private static final Set<String> CAREER_SITE = Set.of(
            "GET /api/v1/public/companies/{company}", "GET /api/v1/public/companies/by-domain",
            "GET /api/v1/public/companies/{company}/feed.json", "GET /api/v1/public/companies/{company}/feed.xml",
            "GET /api/v1/public/companies/{company}/offers",
            "GET /api/v1/public/companies/{company}/offers/{offer}",
            "GET /api/v1/public/companies/{company}/logo");

    /**
     * Routes publiques du site carrière et liens signés (suivi, fichiers) : le jeton désigne les
     * données. Un jeton forgé est refusé, voir {@code ApplicationIT} ; une session de candidat ne vaut que
     * dans son entreprise, voir {@code PortalIT}.
     */
    private static final Set<String> SIGNED_OR_PUBLIC = Set.of(
            "POST /api/v1/public/companies/{company}/offers/{offer}/applications",
            "POST /api/v1/public/companies/{company}/cv-preview",
            "GET /api/v1/public/tracking/{token}", "POST /api/v1/public/tracking/{token}/withdraw",
            "GET /api/v1/public/tracking/{token}/interviews",
            "POST /api/v1/public/tracking/{token}/interviews/{id}/choose",
            "POST /api/v1/public/tracking/{token}/interviews/{id}/decline",
            "GET /api/v1/public/tracking/{token}/interviews/{id}/calendar.ics",
            "GET /api/v1/public/files/{token}", "GET /api/v1/public/attachments/{token}",
            "POST /api/v1/public/tracking/{token}/data-link",
            "POST /api/v1/public/tracking/{token}/talent-pool/consent",
            "POST /api/v1/public/tracking/{token}/talent-pool/withdraw",
            "GET /api/v1/public/data/{token}", "GET /api/v1/public/data/{token}/file",
            "POST /api/v1/public/data/{token}/erasure",
            "GET /api/v1/public/tracking/{token}/messages", "POST /api/v1/public/tracking/{token}/messages",
            "POST /api/v1/public/companies/{company}/portal/links",
            "POST /api/v1/public/companies/{company}/portal/sessions",
            "DELETE /api/v1/public/companies/{company}/portal/sessions/current",
            "GET /api/v1/public/companies/{company}/portal/me",
            "PUT /api/v1/public/companies/{company}/portal/me",
            "POST /api/v1/public/companies/{company}/portal/me/cv",
            "GET /api/v1/public/companies/{company}/portal/me/cv",
            "GET /api/v1/public/companies/{company}/portal/applications",
            "POST /api/v1/public/companies/{company}/portal/data-link",
            "POST /api/v1/public/companies/{company}/portal/talent-pool/consent",
            "POST /api/v1/public/companies/{company}/portal/talent-pool/withdraw",
            "GET /api/v1/public/signatures/{token}", "GET /api/v1/public/signatures/{token}/document",
            "POST /api/v1/public/signatures/{token}/code", "POST /api/v1/public/signatures/{token}/sign",
            "POST /api/v1/public/signatures/{token}/decline",
            "GET /api/v1/public/tests/{token}", "POST /api/v1/public/tests/{token}/start",
            "PUT /api/v1/public/tests/{token}/answers", "POST /api/v1/public/tests/{token}/submit",
            "GET /api/v1/public/tracking/{token}/assessments",
            "GET /api/v1/public/shares/{token}", "GET /api/v1/public/shares/{token}/cv",
            "POST /api/v1/public/shares/{token}/accept", "POST /api/v1/public/shares/{token}/decline",
            "POST /api/v1/public/shares/{token}/withdraw");

    /** Listes communes à toutes les entreprises, sans donnée de l'une d'elles. */
    private static final Set<String> SHARED = Set.of("GET /api/v1/referential/skills");

    /** Réservées à l'éditeur du service : un client doit recevoir 403. */
    private static final Set<String> PLATFORM_ONLY = Set.of("GET /api/v1/platform/companies",
            "GET /api/v1/platform/companies/{companyId}",
            "PUT /api/v1/platform/companies/{companyId}/subscription",
            "POST /api/v1/platform/companies/{companyId}/invoices/{invoiceId}/payment",
            "POST /api/v1/platform/companies/{companyId}/invoices/{invoiceId}/cancel",
            "POST /api/v1/platform/companies/{companyId}/support-session",
            "GET /api/v1/platform/plans", "PUT /api/v1/platform/plans/{code}",
            "GET /api/v1/platform/audit-events");

    /**
     * Appel d'une route avec le jeton de A : chemin visant B, corps éventuel, statut attendu.
     *
     * @param part pour un envoi multipart, nom de la partie qui porte le corps ; sinon {@code null}
     */
    private record Attack(String path, String body, int expectedStatus, String part) {

        private Attack(String path, String body, int expectedStatus) {
            this(path, body, expectedStatus, null);
        }
    }

    /** La candidature de B que A va viser, avec son entretien. */
    private record Victim(String application, String stage, String document, String email, String interview,
            String slot, String candidate, String offer, String expense, String note, String attachment, String pool,
            String reminder, String apiKey, String draft, String approval, String decision, String letter,
            String letterTemplate, String assessment, String test) {
    }

    private static final String TEST = """
            {"title":"Test Secrete","language":"fr","durationMinutes":20,"questions":[
              {"id":"q1","type":"OPEN","prompt":"Question Secrete","points":2}]}""";

    private static final String SLOT = LocalDate.now(ZoneId.of("Africa/Casablanca"))
            .with(TemporalAdjusters.next(DayOfWeek.MONDAY))
            .atTime(10, 0).atZone(ZoneId.of("Africa/Casablanca")).toInstant().toString();

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @Autowired
    private TenantScope tenants;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private SubscriptionService subscriptions;

    @Test
    void noRouteExposesAnotherCompanysData() throws Exception {
        Tenant a = registerCompany("Entreprise A");
        Tenant b = registerCompany("Entreprise B Secrete");
        String victimTemplate = createCustomTemplate(b, "Modèle Secrete");
        String victimOffer = createOffer(b, "Offre Secrete");
        Victim victim = applicationOf(b);
        String invoice = invoiceOf(b);
        List<String> secrets = List.of(b.companyId().toString(), b.adminId().toString(), b.email(), victimOffer,
                victim.application(), victim.email(), victim.interview(), "Secrete");

        Shared shared = sharedWith(b);

        Map<String, Attack> attacks = attacksAgainst(b, victimTemplate, victimOffer, victim, invoice);
        attacks.putAll(sharingAttacks(victim, victimOffer, shared));
        Set<String> declared = new TreeSet<>(attacks.keySet());
        declared.addAll(ANONYMOUS);
        declared.addAll(CAREER_SITE);
        declared.addAll(SIGNED_OR_PUBLIC);
        declared.addAll(PLATFORM_ONLY);
        declared.addAll(SHARED);
        assertThat(apiRoutes()).as("toute route de l'API doit avoir un scénario d'isolation")
                .isSubsetOf(declared);

        // La fiche de B est bien dans son index, sinon la recherche de A ne prouverait rien.
        awaitIndexed(b, victim.email());

        for (var entry : attacks.entrySet()) {
            String route = entry.getKey();
            Attack attack = entry.getValue();
            HttpMethod method = HttpMethod.valueOf(route.substring(0, route.indexOf(' ')));
            RequestBuilder builder;
            if (attack.part() != null) {
                var upload = multipart(method, attack.path());
                if (attack.body() != null) {
                    upload.file(new MockMultipartFile(attack.part(), "", MediaType.APPLICATION_JSON_VALUE,
                            attack.body().getBytes(StandardCharsets.UTF_8)));
                }
                builder = as(a, upload);
            } else {
                var plain = as(a, request(method, attack.path()));
                if (attack.body() != null) {
                    plain.contentType(MediaType.APPLICATION_JSON).content(attack.body());
                }
                builder = plain;
            }
            var response = mvc.perform(builder).andReturn().getResponse();
            // Le message d'erreur reprend le chemin demandé (champ « instance ») : l'attaquant le connaît déjà.
            String content = response.getContentAsString().replace(attack.path().split("\\?")[0], "");
            assertThat(response.getStatus()).as(route).isEqualTo(attack.expectedStatus());
            for (String secret : secrets) {
                assertThat(content).as("%s ne doit pas révéler « %s »", route, secret).doesNotContain(secret);
            }
        }
        for (String route : PLATFORM_ONLY) {
            String path = route.substring(route.indexOf(' ') + 1)
                    .replace("{companyId}", b.companyId().toString())
                    .replace("{invoiceId}", invoice)
                    .replace("{code}", "ENTREPRISE");
            var response = mvc.perform(as(a, request(HttpMethod.valueOf(route.substring(0, route.indexOf(' '))), path))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).as(route).isEqualTo(403);
        }

        // Les données de B sont intactes.
        var after = mvc.perform(as(b, request(HttpMethod.GET, "/api/v1/me"))).andReturn().getResponse();
        assertThat(read(after.getContentAsString()).path("user").path("active").asBoolean()).isTrue();
        assertThat(read(after.getContentAsString()).path("company").path("name").asString())
                .isEqualTo("Entreprise B Secrete");
        var application = send(b, request(HttpMethod.GET, "/api/v1/applications/" + victim.application()), null, 200);
        assertThat(application.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(application.path("stageId").asString()).isEqualTo(victim.stage());
        assertThat(application.path("candidate").path("anonymized").asBoolean()).isFalse();
        var approval = send(b, request(HttpMethod.GET, "/api/v1/approvals/" + victim.approval()), null, 200);
        assertThat(approval.path("approval").path("status").asString()).isEqualTo("PENDING");
        var interview = send(b, request(HttpMethod.GET, "/api/v1/interviews/" + victim.interview()), null, 200);
        assertThat(interview.path("status").asString()).isEqualTo("PROPOSED");
        assertThat(interview.path("slots")).hasSize(1);
        var evaluations = send(b, request(HttpMethod.GET,
                "/api/v1/applications/" + victim.application() + "/evaluations"), null, 200);
        assertThat(evaluations.toString()).contains("Avis Secrete", "Critère Secrete").doesNotContain("Intrus");
        awaitIndexed(b, victim.email());
        assertThat(send(a, request(HttpMethod.GET, "/api/v1/dashboard"), null, 200).path("kpis").path("received")
                .asInt()).isZero();
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/expenses?from=2000-01-01&to=2100-01-01"), null, 200))
                .extracting(e -> e.path("id").asString()).containsExactly(victim.expense());
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/applications/" + victim.application() + "/notes"), null,
                200).path("notes")).hasSize(1);
        var talent = send(b, request(HttpMethod.GET, "/api/v1/candidates/" + victim.candidate() + "/talent"), null,
                200);
        assertThat(talent.path("tags").toString()).contains("Secrete").doesNotContain("Intrus");
        assertThat(talent.path("pools").toString()).contains("Vivier Secrete");
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/reminders?mine=false"), null, 200))
                .extracting(r -> r.path("id").asString()).containsExactly(victim.reminder());
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/applications/" + victim.application() + "/decision"), null,
                200).path("status").asString()).isEqualTo("OPEN");
        var letters = send(b, request(HttpMethod.GET, "/api/v1/applications/" + victim.application() + "/letters"),
                null, 200);
        assertThat(letters).hasSize(1);
        assertThat(letters.path(0).path("status").asString()).isEqualTo("DRAFT");
        assertThat(letters.path(0).path("content").asString()).isEqualTo("Proposition Secrete");
        var tests = send(b, request(HttpMethod.GET, "/api/v1/applications/" + victim.application() + "/assessments"),
                null, 200);
        assertThat(tests.path(0).path("status").asString()).isEqualTo("SENT");
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/sharing/partnerships"), null, 200).path(0).path("status")
                .asString()).isEqualTo("ACTIVE");
        assertThat(send(b, request(HttpMethod.GET, "/api/v1/sharing/received"), null, 200).path(0).path("status")
                .asString()).isEqualTo("NEW");
    }

    /** Un cabinet relié à B, qui lui a transmis une personne avec son accord. */
    private record Shared(String contact, String partnership, String share, String received) {
    }

    private Shared sharedWith(Tenant client) throws Exception {
        Tenant agency = registerAgency("Cabinet Secrete");
        String contact = send(agency, request(HttpMethod.POST, "/api/v1/clients"), "{\"name\":\"Carnet Secrete\"}", 201)
                .path("id").asString();
        String partnership = send(agency, request(HttpMethod.POST, "/api/v1/clients/" + contact + "/invitation"),
                "{\"address\":\"%s\"}".formatted(client.slug()), 201).path("id").asString();
        send(client, request(HttpMethod.POST, "/api/v1/sharing/partnerships/" + partnership + "/accept"), null, 200);
        var offer = publishedOffer(agency, "Mission Secrete");
        String email = "partage-" + client.companyId().toString().substring(24) + "@exemple.ma";
        assertThat(apply(agency.slug(), offer.path("slug").asString(), form(offer, "Secrete", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        var card = send(agency, request(HttpMethod.GET,
                "/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0);
        String share = send(agency, request(HttpMethod.POST,
                "/api/v1/applications/" + card.path("id").asString() + "/shares"),
                "{\"partnershipId\":\"%s\",\"presentation\":\"Avis Secrete\"}".formatted(partnership), 201)
                .path("id").asString();
        String token = linkToken(email, "Cabinet Secrete souhaite", "/partage/");
        send(null, request(HttpMethod.POST, "/api/v1/public/shares/" + token + "/accept"), null, 204);
        String[] received = new String[1];
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            received[0] = send(client, request(HttpMethod.GET, "/api/v1/sharing/received"), null, 200)
                    .path(0).path("id").asString();
            assertThat(received[0]).isNotBlank();
        });
        return new Shared(contact, partnership, share, received[0]);
    }

    /** A n'est pas un cabinet, et n'a aucun lien avec B ni avec le cabinet de B. */
    private Map<String, Attack> sharingAttacks(Victim candidature, String victimOffer, Shared shared) {
        Map<String, Attack> attacks = new LinkedHashMap<>();
        String contact = "/api/v1/clients/" + shared.contact();
        attacks.put("GET /api/v1/clients", new Attack("/api/v1/clients", null, 403));
        attacks.put("POST /api/v1/clients", new Attack("/api/v1/clients", "{\"name\":\"Intrus\"}", 403));
        attacks.put("PUT /api/v1/clients/{id}", new Attack(contact, "{\"name\":\"Intrus\"}", 403));
        attacks.put("DELETE /api/v1/clients/{id}", new Attack(contact, null, 403));
        attacks.put("POST /api/v1/clients/{clientId}/invitation",
                new Attack(contact + "/invitation", "{\"address\":\"intrus\"}", 403));
        attacks.put("GET /api/v1/sharing/summary", new Attack("/api/v1/sharing/summary", null, 200));
        attacks.put("GET /api/v1/sharing/partnerships", new Attack("/api/v1/sharing/partnerships", null, 200));
        for (String action : List.of("accept", "decline", "end")) {
            attacks.put("POST /api/v1/sharing/partnerships/{id}/" + action,
                    new Attack("/api/v1/sharing/partnerships/" + shared.partnership() + "/" + action, null, 404));
        }
        String shares = "/api/v1/applications/" + candidature.application() + "/shares";
        attacks.put("GET /api/v1/applications/{applicationId}/shares", new Attack(shares, null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/shares",
                new Attack(shares, "{\"partnershipId\":\"%s\"}".formatted(shared.partnership()), 404));
        attacks.put("POST /api/v1/sharing/shares/{id}/cancel",
                new Attack("/api/v1/sharing/shares/" + shared.share() + "/cancel", null, 404));
        String received = "/api/v1/sharing/received/" + shared.received();
        attacks.put("GET /api/v1/sharing/received", new Attack("/api/v1/sharing/received", null, 200));
        attacks.put("GET /api/v1/sharing/received/{id}/cv", new Attack(received + "/cv", null, 404));
        attacks.put("POST /api/v1/sharing/received/{id}/add",
                new Attack(received + "/add", "{\"offerId\":\"%s\"}".formatted(victimOffer), 404));
        attacks.put("POST /api/v1/sharing/received/{id}/dismiss", new Attack(received + "/dismiss", null, 404));
        return attacks;
    }

    private void awaitIndexed(Tenant tenant, String email) {
        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> assertThat(send(tenant,
                request(HttpMethod.GET, "/api/v1/search/candidates?q=" + email), null, 200).path("total").asInt())
                .isEqualTo(1));
    }

    private Victim applicationOf(Tenant tenant) throws Exception {
        var offer = publishedOffer(tenant, "Poste Secrete");
        String email = "secrete-" + tenant.companyId().toString().substring(24) + "@exemple.ma";
        var form = form(offer, "Secrete", email, "no");
        form.put("talentPool", true);
        assertThat(apply(tenant.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
        var card = send(tenant, request(HttpMethod.GET,
                "/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0);
        var detail = send(tenant, request(HttpMethod.GET, "/api/v1/applications/" + card.path("id").asString()),
                null, 200);
        var interview = send(tenant, request(HttpMethod.POST,
                "/api/v1/applications/" + card.path("id").asString() + "/interviews"),
                interviewRequest(tenant.adminId().toString()), 201);
        evaluate(tenant, offer.path("id").asString(), card.path("id").asString(), card.path("stageId").asString());
        String expense = send(tenant, request(HttpMethod.POST, "/api/v1/expenses"), """
                {"label":"Dépense Secrete","amount":900,"offerId":"%s","spentOn":"%s"}"""
                .formatted(offer.path("id").asString(), LocalDate.now()), 201).path("id").asString();
        String candidate = card.path("candidateId").asString();
        var note = mvc.perform(as(tenant, multipart("/api/v1/applications/" + card.path("id").asString() + "/notes")
                        .file(new MockMultipartFile("note", "", MediaType.APPLICATION_JSON_VALUE,
                                "{\"body\":\"Note Secrete\"}".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("files", "Secrete.pdf", "application/pdf", PDF))))
                .andReturn().getResponse();
        assertThat(note.getStatus()).as(note.getContentAsString()).isEqualTo(201);
        var written = read(note.getContentAsString());
        send(tenant, request(HttpMethod.PUT, "/api/v1/candidates/" + candidate + "/tags"),
                "{\"tags\":[\"Secrete\"]}", 200);
        String pool = send(tenant, request(HttpMethod.POST, "/api/v1/pools"), "{\"name\":\"Vivier Secrete\"}", 201)
                .path("id").asString();
        send(tenant, request(HttpMethod.POST, "/api/v1/pools/" + pool + "/members"),
                "{\"candidateIds\":[\"%s\"]}".formatted(candidate), 200);
        String reminder = send(tenant, request(HttpMethod.POST, "/api/v1/candidates/" + candidate + "/reminders"),
                "{\"dueOn\":\"%s\",\"note\":\"Relance Secrete\"}".formatted(LocalDate.now().plusDays(7)), 201)
                .path("id").asString();
        String apiKey = send(tenant, request(HttpMethod.POST, "/api/v1/api-keys"),
                "{\"name\":\"Partenaire Secrete\",\"channel\":\"JOB_BOARD\"}", 201).path("key").path("id").asString();
        // Circuit de validation et demande en cours sur un brouillon.
        send(tenant, request(HttpMethod.PUT, "/api/v1/offer-approval-rules"),
                "{\"steps\":[{\"name\":\"Validation Secrete\",\"approverId\":\"%s\"}]}"
                        .formatted(tenant.adminId()), 200);
        String draft = createOffer(tenant, "Brouillon Secrete");
        String approval = send(tenant, request(HttpMethod.POST, "/api/v1/offers/" + draft + "/approval"),
                "{\"note\":\"Demande Secrete\"}", 201).path("id").asString();
        // Décision en cours, modèle de lettre et brouillon de lettre d'offre.
        String decision = send(tenant, request(HttpMethod.POST,
                "/api/v1/applications/" + card.path("id").asString() + "/decision"),
                "{\"participantIds\":[\"%s\"],\"question\":\"Question Secrete\"}".formatted(tenant.adminId()), 201)
                .path("id").asString();
        String letterTemplate = send(tenant, request(HttpMethod.POST, "/api/v1/letter-templates"),
                "{\"name\":\"Lettre Secrete\",\"locale\":\"fr\",\"body\":\"Texte Secrete\"}", 201)
                .path("id").asString();
        String letter = send(tenant, request(HttpMethod.POST,
                "/api/v1/applications/" + card.path("id").asString() + "/letters"), """
                {"locale":"fr","content":"Proposition Secrete","respondBy":"%s"}"""
                .formatted(LocalDate.now().plusDays(7)), 201).path("id").asString();
        // Un test de la bibliothèque, envoyé à cette candidature.
        String assessment = send(tenant, request(HttpMethod.POST, "/api/v1/assessments"), TEST, 201)
                .path("id").asString();
        String test = send(tenant, request(HttpMethod.POST,
                "/api/v1/applications/" + card.path("id").asString() + "/assessments"),
                "{\"assessmentId\":\"%s\"}".formatted(assessment), 201).path("id").asString();
        return new Victim(card.path("id").asString(), card.path("stageId").asString(),
                detail.path("cvDocumentId").asString(), email, interview.path("id").asString(),
                interview.path("slots").path(0).path("id").asString(), candidate, offer.path("id").asString(), expense,
                written.path("id").asString(), written.path("attachments").path(0).path("id").asString(), pool,
                reminder, apiKey, draft, approval, decision, letter, letterTemplate, assessment, test);
    }

    /** Une grille et un avis, dont les textes ne doivent jamais sortir de l'entreprise. */
    private void evaluate(Tenant tenant, String offer, String application, String stage) throws Exception {
        var grid = send(tenant, request(HttpMethod.PUT,
                "/api/v1/offers/" + offer + "/stages/" + stage + "/scorecard"),
                "{\"criteria\":[{\"label\":\"Critère Secrete\",\"weight\":3}]}", 200);
        send(tenant, request(HttpMethod.POST,
                "/api/v1/applications/" + application + "/evaluations/" + stage + "/submit"), """
                        {"ratings":[{"criterionId":"%s","score":3}],"comment":"Avis Secrete",
                         "recommendation":"YES"}""".formatted(grid.path("criteria").path(0).path("id").asString()), 200);
    }

    @Test
    void careerSiteShowsOnlyPublishedOffers() throws Exception {
        Tenant a = registerCompany("Carriere A");
        Tenant b = registerCompany("Carriere B");
        createOffer(b, "Brouillon confidentiel");
        String published = createOffer(b, "Poste ouvert");
        mvc.perform(as(b, request(HttpMethod.POST, "/api/v1/offers/" + published + "/publish")))
                .andExpect(status().isOk());

        var list = mvc.perform(request(HttpMethod.GET, "/api/v1/public/companies/" + b.slug() + "/offers"))
                .andReturn().getResponse().getContentAsString();
        assertThat(list).contains("Poste ouvert").doesNotContain("Brouillon");
        var detail = mvc.perform(request(HttpMethod.GET,
                        "/api/v1/public/companies/" + b.slug() + "/offers/poste-ouvert"))
                .andReturn().getResponse().getContentAsString();
        assertThat(detail).contains("Poste ouvert").doesNotContain("eliminatory", "acceptedAnswers", "weight",
                "recruiterId", published);
        mvc.perform(request(HttpMethod.GET, "/api/v1/public/companies/" + b.slug() + "/offers/brouillon-confidentiel"))
                .andExpect(status().isNotFound());
        // L'offre d'une entreprise n'est pas lisible sous le nom d'une autre.
        mvc.perform(request(HttpMethod.GET, "/api/v1/public/companies/" + a.slug() + "/offers/poste-ouvert"))
                .andExpect(status().isNotFound());
    }

    private String createOffer(Tenant tenant, String title) throws Exception {
        String response = mvc.perform(as(tenant, request(HttpMethod.POST, "/api/v1/offers"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(offerJson(title, null)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return read(response).path("id").asString();
    }

    private static String interviewRequest(String interviewer) {
        return """
                {"participants":[{"userId":"%s","mandatory":true}],"mode":"PHONE","durationMinutes":60,
                 "note":"Secrete","slots":["%s"]}""".formatted(interviewer, SLOT);
    }

    private static String offerJson(String title, String managerId) {
        return """
                {"title":"%s","description":"Description Secrete","language":"fr","city":"Safi",
                 "workMode":"ONSITE","contractType":"CDI",
                 "skills":[{"name":"Java","weight":5,"required":true}],
                 "questions":[{"label":"Permis de travail ?","type":"YES_NO","eliminatory":true,
                               "acceptedAnswers":["yes"]}]%s}""".formatted(title,
                managerId == null ? "" : ",\"managerId\":\"" + managerId + "\"");
    }

    /** Une facture de B, que A ne doit pas pouvoir lire. */
    private String invoiceOf(Tenant tenant) throws Exception {
        send(tenant, request(HttpMethod.PUT, "/api/v1/subscription/plan"), "{\"planCode\":\"CROISSANCE\"}", 200);
        tenants.run(tenant.companyId(),
                () -> jdbc.sql("update subscription set next_invoice_on = current_date").update());
        tenants.execute(tenant.companyId(), subscriptions::issueDueInvoices);
        return send(tenant, request(HttpMethod.GET, "/api/v1/subscription/invoices"), null, 200)
                .path(0).path("id").asString();
    }

    private Map<String, Attack> attacksAgainst(Tenant victim, String victimTemplate, String victimOffer,
            Victim candidature, String invoice) {
        Map<String, Attack> attacks = new LinkedHashMap<>();
        attacks.put("GET /api/v1/subscription", new Attack("/api/v1/subscription", null, 200));
        attacks.put("PUT /api/v1/subscription/plan",
                new Attack("/api/v1/subscription/plan", "{\"planCode\":\"CROISSANCE\"}", 200));
        attacks.put("PUT /api/v1/subscription/billing",
                new Attack("/api/v1/subscription/billing", "{\"name\":\"Entreprise A\"}", 200));
        attacks.put("GET /api/v1/subscription/invoices", new Attack("/api/v1/subscription/invoices", null, 200));
        attacks.put("GET /api/v1/subscription/invoices/{id}",
                new Attack("/api/v1/subscription/invoices/" + invoice, null, 404));
        attacks.put("GET /api/v1/me", new Attack("/api/v1/me", null, 200));
        attacks.put("GET /api/v1/company", new Attack("/api/v1/company", null, 200));
        attacks.put("GET /api/v1/company/site", new Attack("/api/v1/company/site", null, 200));
        attacks.put("PUT /api/v1/company", new Attack("/api/v1/company", """
                {"name":"Entreprise A","defaultLocale":"fr","timezone":"Africa/Casablanca",
                 "brandColor":"#112233","retentionMonths":12}""", 200));
        // Le logo déposé est toujours celui de sa propre entreprise.
        attacks.put("PUT /api/v1/company/logo", new Attack("/api/v1/company/logo", null, 400, "logo"));
        attacks.put("DELETE /api/v1/company/logo", new Attack("/api/v1/company/logo", null, 200));
        attacks.put("GET /api/v1/users", new Attack("/api/v1/users", null, 200));
        attacks.put("POST /api/v1/users", new Attack("/api/v1/users", """
                {"email":"intrus@exemple.ma","fullName":"Intrus","role":"RECRUITER",
                 "password":"motdepasse-123"}""", 201));
        attacks.put("PATCH /api/v1/users/{id}",
                new Attack("/api/v1/users/" + victim.adminId(), "{\"active\":false}", 404));
        attacks.put("GET /api/v1/candidates/{candidateId}/export",
                new Attack("/api/v1/candidates/" + candidature.candidate() + "/export", null, 404));
        attacks.put("DELETE /api/v1/candidates/{candidateId}/personal-data",
                new Attack("/api/v1/candidates/" + candidature.candidate() + "/personal-data", null, 404));
        attacks.put("GET /api/v1/compliance/retention", new Attack("/api/v1/compliance/retention", null, 200));
        attacks.put("GET /api/v1/search/candidates",
                new Attack("/api/v1/search/candidates?q=" + candidature.email(), null, 200));
        // La reconstruction ne porte que sur son propre index.
        attacks.put("POST /api/v1/search/reindex", new Attack("/api/v1/search/reindex", null, 202));
        // La purge ne porte que sur sa propre entreprise.
        attacks.put("POST /api/v1/compliance/retention/run",
                new Attack("/api/v1/compliance/retention/run", null, 200));
        attacks.put("GET /api/v1/audit-events",
                new Attack("/api/v1/audit-events?entityId=" + victim.companyId(), null, 200));
        attacks.put("GET /api/v1/message-templates", new Attack("/api/v1/message-templates", null, 200));
        attacks.put("POST /api/v1/message-templates", new Attack("/api/v1/message-templates", """
                {"locale":"fr","name":"Relance","subject":"Bonjour","body":"{{candidate.firstName}}"}""", 201));
        attacks.put("PUT /api/v1/message-templates/{key}/{locale}",
                new Attack("/api/v1/message-templates/" + victimTemplate + "/fr", """
                        {"name":"Vol","subject":"Vol","body":"Vol"}""", 404));
        attacks.put("DELETE /api/v1/message-templates/{key}/{locale}",
                new Attack("/api/v1/message-templates/" + victimTemplate + "/fr", null, 404));
        attacks.put("POST /api/v1/message-templates/preview", new Attack("/api/v1/message-templates/preview", """
                {"subject":"{{company.name}}","body":"Bonjour {{candidate.firstName}}"}""", 200));
        attacks.put("GET /api/v1/offers", new Attack("/api/v1/offers", null, 200));
        attacks.put("GET /api/v1/offers/{id}", new Attack("/api/v1/offers/" + victimOffer, null, 404));
        // Confier une offre à une personne d'une autre entreprise est refusé.
        attacks.put("POST /api/v1/offers",
                new Attack("/api/v1/offers", offerJson("Poste", victim.adminId().toString()), 400));
        attacks.put("PUT /api/v1/offers/{id}",
                new Attack("/api/v1/offers/" + victimOffer, offerJson("Vol", null), 404));
        for (String action : List.of("publish", "close", "archive", "duplicate")) {
            attacks.put("POST /api/v1/offers/{id}/" + action,
                    new Attack("/api/v1/offers/" + victimOffer + "/" + action, null, 404));
        }
        attacks.put("DELETE /api/v1/offers/{id}", new Attack("/api/v1/offers/" + victimOffer, null, 404));

        String offerApplications = "/api/v1/offers/" + victimOffer + "/applications";
        attacks.put("GET /api/v1/offers/{offerId}/applications", new Attack(offerApplications, null, 404));
        attacks.put("POST /api/v1/offers/{offerId}/applications", new Attack(offerApplications, """
                {"firstName":"Intrus","lastName":"Test","source":"MANUAL","sendEmail":false}""", 404, "application"));
        attacks.put("GET /api/v1/applications/counts",
                new Attack("/api/v1/applications/counts?offerIds=" + victimOffer, null, 200));
        String application = "/api/v1/applications/" + candidature.application();
        attacks.put("GET /api/v1/applications/{id}", new Attack(application, null, 404));
        attacks.put("POST /api/v1/applications/move", new Attack("/api/v1/applications/move",
                "{\"ids\":[\"%s\"],\"stageId\":\"%s\"}".formatted(candidature.application(), candidature.stage()),
                404));
        attacks.put("POST /api/v1/applications/reject", new Attack("/api/v1/applications/reject",
                "{\"ids\":[\"%s\"],\"reason\":\"OTHER\",\"sendEmail\":true}".formatted(candidature.application()),
                404));
        attacks.put("POST /api/v1/applications/{id}/reopen", new Attack(application + "/reopen", null, 404));
        attacks.put("POST /api/v1/applications/{id}/keep", new Attack(application + "/keep", null, 404));
        attacks.put("POST /api/v1/applications/{id}/messages", new Attack(application + "/messages", """
                {"subject":"Bonjour","body":"Bonjour"}""", 404));
        attacks.put("POST /api/v1/applications/{id}/messages/read",
                new Attack(application + "/messages/read", null, 404));
        attacks.put("GET /api/v1/applications/{id}/documents/{documentId}/link",
                new Attack(application + "/documents/" + candidature.document() + "/link", null, 404));
        attacks.put("GET /api/v1/applications/{applicationId}/duplicates",
                new Attack(application + "/duplicates", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/duplicates/{candidateId}/merge",
                new Attack(application + "/duplicates/" + UUID.randomUUID() + "/merge", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/duplicates/{candidateId}/dismiss",
                new Attack(application + "/duplicates/" + UUID.randomUUID() + "/dismiss", null, 404));
        attacks.put("GET /api/v1/applications/{applicationId}/merges",
                new Attack(application + "/merges", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/merges/{mergeId}/undo",
                new Attack(application + "/merges/" + UUID.randomUUID() + "/undo", "{\"differentPeople\":false}",
                        404));
        attacks.put("GET /api/v1/applications/{applicationId}/cv-analysis",
                new Attack(application + "/cv-analysis", null, 404));
        attacks.put("PUT /api/v1/applications/{applicationId}/cv-analysis",
                new Attack(application + "/cv-analysis", "{\"experienceMonths\":12}", 404));
        attacks.put("POST /api/v1/applications/{applicationId}/cv-analysis/retry",
                new Attack(application + "/cv-analysis/retry", null, 404));
        attacks.put("GET /api/v1/applications/{applicationId}/score",
                new Attack(application + "/score", null, 404));
        attacks.put("PUT /api/v1/applications/{applicationId}/score",
                new Attack(application + "/score", "{\"criterion\":\"experience\",\"ratio\":1}", 404));
        attacks.put("POST /api/v1/offers/{offerId}/score",
                new Attack("/api/v1/offers/" + victimOffer + "/score", null, 404));
        String pipeline = """
                {"stages":[{"name":"Tri","kind":"SCREENING"}]}""";
        attacks.put("GET /api/v1/offers/{offerId}/pipeline",
                new Attack("/api/v1/offers/" + victimOffer + "/pipeline", null, 404));
        attacks.put("PUT /api/v1/offers/{offerId}/pipeline",
                new Attack("/api/v1/offers/" + victimOffer + "/pipeline", pipeline, 404));
        attacks.put("GET /api/v1/pipeline-template", new Attack("/api/v1/pipeline-template", null, 200));
        attacks.put("PUT /api/v1/pipeline-template", new Attack("/api/v1/pipeline-template", pipeline, 200));

        attacks.put("GET /api/v1/me/agenda", new Attack("/api/v1/me/agenda", null, 200));
        attacks.put("PUT /api/v1/me/agenda/hours", new Attack("/api/v1/me/agenda/hours", """
                {"timeZone":"Africa/Casablanca","days":["MONDAY"],"start":"09:00","end":"18:00"}""", 200));
        // L'agenda relié est toujours le sien ; l'adresse visée ici ne répond pas.
        attacks.put("POST /api/v1/me/agenda/discover", new Attack("/api/v1/me/agenda/discover", """
                {"address":"http://127.0.0.1:1/","username":"x","password":"y"}""", 400));
        attacks.put("PUT /api/v1/me/agenda/calendar", new Attack("/api/v1/me/agenda/calendar", """
                {"url":"http://127.0.0.1:1/x/","username":"x","password":"y"}""", 400));
        attacks.put("DELETE /api/v1/me/agenda/calendar", new Attack("/api/v1/me/agenda/calendar", null, 204));
        attacks.put("GET /api/v1/interviewers", new Attack("/api/v1/interviewers", null, 200));

        attacks.put("GET /api/v1/applications/{applicationId}/interviews",
                new Attack(application + "/interviews", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/interviews/suggestions",
                new Attack(application + "/interviews/suggestions", """
                        {"participants":[{"userId":"%s","mandatory":true}],"durationMinutes":60}"""
                        .formatted(victim.adminId()), 404));
        attacks.put("POST /api/v1/applications/{applicationId}/interviews",
                new Attack(application + "/interviews", interviewRequest(victim.adminId().toString()), 404));
        attacks.put("GET /api/v1/interviews", new Attack("/api/v1/interviews", null, 200));
        String interview = "/api/v1/interviews/" + candidature.interview();
        attacks.put("GET /api/v1/interviews/{id}", new Attack(interview, null, 404));
        attacks.put("POST /api/v1/interviews/{id}/slots",
                new Attack(interview + "/slots", "{\"slots\":[\"%s\"]}".formatted(SLOT), 404));
        attacks.put("POST /api/v1/interviews/{id}/slots/{slotId}/confirm",
                new Attack(interview + "/slots/" + candidature.slot() + "/confirm", null, 404));
        attacks.put("POST /api/v1/interviews/{id}/cancel",
                new Attack(interview + "/cancel", "{\"notifyCandidate\":true}", 404));
        attacks.put("POST /api/v1/interviews/{id}/accept-change",
                new Attack(interview + "/accept-change", "{\"userId\":\"%s\"}".formatted(victim.adminId()), 404));
        attacks.put("POST /api/v1/interviews/{id}/keep", new Attack(interview + "/keep", null, 404));
        attacks.put("POST /api/v1/interviews/{id}/sync", new Attack(interview + "/sync", null, 404));

        String grid = "/api/v1/offers/" + candidature.offer() + "/stages/" + candidature.stage() + "/scorecard";
        attacks.put("GET /api/v1/offers/{offerId}/stages/{stageId}/scorecard", new Attack(grid, null, 404));
        attacks.put("PUT /api/v1/offers/{offerId}/stages/{stageId}/scorecard",
                new Attack(grid, "{\"criteria\":[{\"label\":\"Intrus\",\"weight\":1}]}", 404));
        String evaluations = application + "/evaluations";
        String evaluation = evaluations + "/" + candidature.stage();
        String sheet = "{\"ratings\":[],\"comment\":\"Intrus\",\"recommendation\":\"NO\"}";
        attacks.put("GET /api/v1/applications/{applicationId}/evaluations", new Attack(evaluations, null, 404));
        attacks.put("PUT /api/v1/applications/{applicationId}/evaluations/{stageId}",
                new Attack(evaluation, sheet, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/evaluations/{stageId}/submit",
                new Attack(evaluation + "/submit", sheet, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/evaluations/{stageId}/reveal",
                new Attack(evaluation + "/reveal", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/evaluations/{stageId}/requests",
                new Attack(evaluation + "/requests", "{\"userIds\":[\"%s\"]}".formatted(victim.adminId()), 404));
        attacks.put("GET /api/v1/evaluations/pending", new Attack("/api/v1/evaluations/pending", null, 200));
        attacks.put("GET /api/v1/dashboard", new Attack("/api/v1/dashboard?offerId=" + candidature.offer(), null, 404));
        attacks.put("GET /api/v1/equity",
                new Attack("/api/v1/equity?offerId=" + candidature.offer(), null, 404));
        attacks.put("GET /api/v1/expenses", new Attack("/api/v1/expenses?from=2000-01-01&to=2100-01-01", null, 200));
        attacks.put("POST /api/v1/expenses", new Attack("/api/v1/expenses", """
                {"label":"Intrus","amount":1,"offerId":"%s","spentOn":"2026-01-01"}""".formatted(candidature.offer()),
                404));
        attacks.put("DELETE /api/v1/expenses/{id}",
                new Attack("/api/v1/expenses/" + candidature.expense(), null, 404));

        attacks.put("GET /api/v1/applications/{applicationId}/notes",
                new Attack(application + "/notes", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/notes",
                new Attack(application + "/notes", "{\"body\":\"Intrus\"}", 404, "note"));
        attacks.put("POST /api/v1/applications/{applicationId}/notes/read",
                new Attack(application + "/notes/read", null, 404));
        attacks.put("DELETE /api/v1/notes/{noteId}",
                new Attack("/api/v1/notes/" + candidature.note(), null, 404));
        attacks.put("GET /api/v1/notes/attachments/{attachmentId}/link",
                new Attack("/api/v1/notes/attachments/" + candidature.attachment() + "/link", null, 404));
        attacks.put("GET /api/v1/mentions", new Attack("/api/v1/mentions", null, 200));

        String person = "/api/v1/candidates/" + candidature.candidate();
        attacks.put("GET /api/v1/tags", new Attack("/api/v1/tags", null, 200));
        attacks.put("PUT /api/v1/candidates/{candidateId}/tags",
                new Attack(person + "/tags", "{\"tags\":[\"Intrus\"]}", 404));
        attacks.put("POST /api/v1/candidates/tags", new Attack("/api/v1/candidates/tags",
                "{\"candidateIds\":[\"%s\"],\"tags\":[\"Intrus\"]}".formatted(candidature.candidate()), 404));
        attacks.put("GET /api/v1/candidates/{candidateId}/talent", new Attack(person + "/talent", null, 404));
        attacks.put("POST /api/v1/candidates/{candidateId}/talent-consent-request",
                new Attack(person + "/talent-consent-request", null, 404));
        attacks.put("GET /api/v1/pools", new Attack("/api/v1/pools", null, 200));
        attacks.put("POST /api/v1/pools", new Attack("/api/v1/pools", "{\"name\":\"Intrus\"}", 201));
        String pool = "/api/v1/pools/" + candidature.pool();
        attacks.put("GET /api/v1/pools/{poolId}", new Attack(pool, null, 404));
        attacks.put("PUT /api/v1/pools/{poolId}", new Attack(pool, "{\"name\":\"Vol\"}", 404));
        attacks.put("DELETE /api/v1/pools/{poolId}", new Attack(pool, null, 404));
        attacks.put("GET /api/v1/pools/{poolId}/members", new Attack(pool + "/members", null, 404));
        attacks.put("POST /api/v1/pools/{poolId}/members", new Attack(pool + "/members",
                "{\"candidateIds\":[\"%s\"]}".formatted(candidature.candidate()), 404));
        attacks.put("DELETE /api/v1/pools/{poolId}/members/{candidateId}",
                new Attack(pool + "/members/" + candidature.candidate(), null, 404));
        attacks.put("GET /api/v1/reminders", new Attack("/api/v1/reminders?mine=false", null, 200));
        attacks.put("GET /api/v1/candidates/{candidateId}/reminders", new Attack(person + "/reminders", null, 404));
        attacks.put("POST /api/v1/candidates/{candidateId}/reminders", new Attack(person + "/reminders",
                "{\"dueOn\":\"2100-01-01\",\"note\":\"Intrus\"}", 404));
        attacks.put("POST /api/v1/reminders/{reminderId}/done",
                new Attack("/api/v1/reminders/" + candidature.reminder() + "/done", null, 404));
        attacks.put("DELETE /api/v1/reminders/{reminderId}",
                new Attack("/api/v1/reminders/" + candidature.reminder(), null, 404));
        String approvalOffer = "/api/v1/offers/" + candidature.draft() + "/approval";
        attacks.put("GET /api/v1/offer-approval-rules", new Attack("/api/v1/offer-approval-rules", null, 200));
        attacks.put("PUT /api/v1/offer-approval-rules", new Attack("/api/v1/offer-approval-rules",
                "{\"steps\":[{\"name\":\"Intrus\",\"approverId\":\"%s\"}]}".formatted(victim.adminId()), 400));
        attacks.put("GET /api/v1/offers/{id}/approval", new Attack(approvalOffer, null, 404));
        attacks.put("POST /api/v1/offers/{id}/approval", new Attack(approvalOffer, "{}", 404));
        attacks.put("DELETE /api/v1/offers/{id}/approval", new Attack(approvalOffer, null, 404));
        attacks.put("GET /api/v1/approvals", new Attack("/api/v1/approvals", null, 200));
        attacks.put("GET /api/v1/approvals/{id}", new Attack("/api/v1/approvals/" + candidature.approval(), null, 404));
        attacks.put("POST /api/v1/approvals/{id}/decision", new Attack(
                "/api/v1/approvals/" + candidature.approval() + "/decision", "{\"approve\":true}", 404));

        attacks.put("GET /api/v1/api-keys", new Attack("/api/v1/api-keys", null, 200));
        attacks.put("POST /api/v1/api-keys",
                new Attack("/api/v1/api-keys", "{\"name\":\"Intrus\",\"channel\":\"AGENCY\"}", 201));
        attacks.put("DELETE /api/v1/api-keys/{id}", new Attack("/api/v1/api-keys/" + candidature.apiKey(), null, 404));
        // Les routes des partenaires n'acceptent que leurs clés : le jeton d'un administrateur est refusé.
        attacks.put("GET /api/v1/integrations/me", new Attack("/api/v1/integrations/me", null, 401));
        attacks.put("POST /api/v1/integrations/offers/{offer}/applications",
                new Attack("/api/v1/integrations/offers/offre-secrete/applications", "{}", 401, "application"));
        String decision = "/api/v1/decisions/" + candidature.decision();
        attacks.put("GET /api/v1/applications/{applicationId}/decision",
                new Attack(application + "/decision", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/decision", new Attack(application + "/decision",
                "{\"participantIds\":[\"%s\"]}".formatted(victim.adminId()), 404));
        attacks.put("PUT /api/v1/decisions/{id}/vote",
                new Attack(decision + "/vote", "{\"choice\":\"FAVOR\",\"comment\":\"Intrus\"}", 404));
        attacks.put("POST /api/v1/decisions/{id}/conclude",
                new Attack(decision + "/conclude", "{\"outcome\":\"REJECT\"}", 404));
        attacks.put("DELETE /api/v1/decisions/{id}", new Attack(decision, null, 404));
        attacks.put("GET /api/v1/decisions/pending", new Attack("/api/v1/decisions/pending", null, 200));
        attacks.put("GET /api/v1/letter-templates", new Attack("/api/v1/letter-templates", null, 200));
        attacks.put("POST /api/v1/letter-templates", new Attack("/api/v1/letter-templates",
                "{\"name\":\"Lettre A\",\"locale\":\"fr\",\"body\":\"{{company.name}}\"}", 201));
        attacks.put("PUT /api/v1/letter-templates/{id}", new Attack(
                "/api/v1/letter-templates/" + candidature.letterTemplate(),
                "{\"name\":\"Vol\",\"locale\":\"fr\",\"body\":\"Vol\"}", 404));
        attacks.put("DELETE /api/v1/letter-templates/{id}",
                new Attack("/api/v1/letter-templates/" + candidature.letterTemplate(), null, 404));
        attacks.put("GET /api/v1/applications/{applicationId}/letters",
                new Attack(application + "/letters", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/letters/preview",
                new Attack(application + "/letters/preview", """
                        {"locale":"fr","startDate":"2027-02-01","salary":12000,"currency":"MAD","period":"MONTH",
                         "respondBy":"2027-01-15","signatoryName":"Intrus"}""", 404));
        String content = "{\"locale\":\"fr\",\"content\":\"Vol\",\"respondBy\":\"%s\"}"
                .formatted(LocalDate.now().plusDays(7));
        attacks.put("POST /api/v1/applications/{applicationId}/letters",
                new Attack(application + "/letters", content, 404));
        String letter = "/api/v1/letters/" + candidature.letter();
        attacks.put("PUT /api/v1/letters/{id}", new Attack(letter, content, 404));
        attacks.put("GET /api/v1/letters/{id}/pdf", new Attack(letter + "/pdf", null, 404));
        attacks.put("POST /api/v1/letters/{id}/send", new Attack(letter + "/send", null, 404));
        attacks.put("POST /api/v1/letters/{id}/cancel", new Attack(letter + "/cancel", null, 404));

        attacks.put("GET /api/v1/assessments", new Attack("/api/v1/assessments", null, 200));
        attacks.put("POST /api/v1/assessments", new Attack("/api/v1/assessments", TEST.replace("Secrete", "A"), 201));
        String assessment = "/api/v1/assessments/" + candidature.assessment();
        attacks.put("GET /api/v1/assessments/{id}", new Attack(assessment, null, 404));
        attacks.put("PUT /api/v1/assessments/{id}", new Attack(assessment, TEST.replace("Secrete", "Vol"), 404));
        attacks.put("DELETE /api/v1/assessments/{id}", new Attack(assessment, null, 404));
        attacks.put("GET /api/v1/applications/{applicationId}/assessments",
                new Attack(application + "/assessments", null, 404));
        attacks.put("POST /api/v1/applications/{applicationId}/assessments", new Attack(application + "/assessments",
                "{\"assessmentId\":\"%s\"}".formatted(candidature.assessment()), 404));
        attacks.put("GET /api/v1/assessment-sessions/to-grade",
                new Attack("/api/v1/assessment-sessions/to-grade", null, 200));
        String copy = "/api/v1/assessment-sessions/" + candidature.test();
        attacks.put("GET /api/v1/assessment-sessions/{id}", new Attack(copy, null, 404));
        attacks.put("PUT /api/v1/assessment-sessions/{id}/grades", new Attack(copy + "/grades",
                "{\"grades\":[{\"questionId\":\"q1\",\"points\":1}]}", 404));
        attacks.put("POST /api/v1/assessment-sessions/{id}/cancel", new Attack(copy + "/cancel", null, 404));
        return attacks;
    }

    private String createCustomTemplate(Tenant tenant, String name) throws Exception {
        String response = mvc.perform(as(tenant, request(HttpMethod.POST, "/api/v1/message-templates"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locale\":\"fr\",\"name\":\"" + name
                                + "\",\"subject\":\"Secrete\",\"body\":\"Secrete\"}"))
                .andReturn().getResponse().getContentAsString();
        return read(response).path("key").asString();
    }

    private List<String> apiRoutes() {
        List<String> routes = new ArrayList<>();
        mappings.getHandlerMethods().forEach((info, method) -> {
            for (String pattern : info.getPatternValues()) {
                if (!pattern.startsWith("/api/")) {
                    continue;
                }
                info.getMethodsCondition().getMethods()
                        .forEach(http -> routes.add(http.name() + " " + pattern));
            }
        });
        assertThat(routes).isNotEmpty();
        return routes;
    }
}

package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ma.talenthub.billing.domain.SubscriptionAlerts;
import ma.talenthub.billing.domain.SubscriptionService;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** Abonnements (E5) : essai, quotas, factures, alertes, console de l'éditeur et support tracé. */
class SubscriptionIT extends IntegrationTest {

    @Autowired
    private TenantScope tenants;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private SubscriptionService subscriptions;

    @Autowired
    private SubscriptionAlerts alerts;

    private final LocalDate today = LocalDate.now(ZoneId.of("Africa/Casablanca"));

    @Test
    void aNewCompanyStartsWithATrialOfTheGrowthPlan() throws Exception {
        Tenant company = registerCompany("Essai SARL");

        JsonNode overview = send(company, get("/api/v1/subscription"), null, 200);
        assertThat(overview.path("subscription").path("status").asString()).isEqualTo("TRIAL");
        assertThat(overview.path("subscription").path("trialEndsOn").asString()).isEqualTo(today.plusDays(14).toString());
        assertThat(overview.path("plan").path("code").asString()).isEqualTo("CROISSANCE");
        assertThat(overview.path("usage").path("users").asInt()).isEqualTo(1);
        assertThat(overview.path("usage").path("offers").asInt()).isZero();
        assertThat(overview.path("plans")).hasSize(3);
    }

    @Test
    void thePlanLimitsOffersAndUsers() throws Exception {
        Tenant company = registerCompany("Quotas SARL");
        choose(company, "ESSENTIEL", 200);

        List<String> offers = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            offers.add(publishedOffer(company, "Poste " + i).path("id").asString());
        }
        String sixth = draft(company, "Poste 6");
        assertThat(publish(company, sixth, 409).path("code").asString()).isEqualTo("quota.offers");
        send(company, post("/api/v1/offers/" + offers.getFirst() + "/close"), null, 200);
        publish(company, sixth, 200);

        String first = createUser(company, "r1", 201).path("id").asString();
        createUser(company, "r2", 201);
        assertThat(createUser(company, "r3", 409).path("code").asString()).isEqualTo("quota.users");
        send(company, patch("/api/v1/users/" + first), "{\"active\":false}", 200);
        createUser(company, "r4", 201);
        JsonNode refused = send(company, patch("/api/v1/users/" + first), "{\"active\":true}", 409);
        assertThat(refused.path("code").asString()).isEqualTo("quota.users");
    }

    @Test
    void aPlanSmallerThanTheCurrentUsageIsRefused() throws Exception {
        Tenant company = registerCompany("Trop grande");
        for (String name : List.of("a", "b", "c")) {
            createUser(company, name, 201);
        }

        assertThat(choose(company, "ESSENTIEL", 409).path("code").asString())
                .isEqualTo("subscription.usage_exceeds_plan");
        assertThat(choose(company, "ENTREPRISE", 200).path("subscription").path("status").asString())
                .isEqualTo("ACTIVE");
    }

    @Test
    void afterTheTrialNothingNewIsPublishedButApplicationsStillArrive() throws Exception {
        Tenant company = registerCompany("Essai fini");
        JsonNode offer = publishedOffer(company, "Poste ouvert");
        String waiting = draft(company, "Poste en attente");
        sql(company, "update subscription set trial_ends_on = current_date - 1");

        assertThat(publish(company, waiting, 409).path("code").asString()).isEqualTo("subscription.trial_ended");
        assertThat(createUser(company, "x", 409).path("code").asString()).isEqualTo("subscription.trial_ended");
        assertThat(apply(company.slug(), offer.path("slug").asString(),
                form(offer, "Imane", "imane@exemple.ma", "yes"), PDF).getStatus()).isEqualTo(202);
    }

    @Test
    void eachMonthIsInvoicedOnce() throws Exception {
        Tenant company = registerCompany("Facturée");
        choose(company, "ESSENTIEL", 200);
        send(company, put("/api/v1/subscription/billing"),
                "{\"name\":\"Facturée SA\",\"address\":\"1 rue du Port, Safi\",\"taxId\":\"001234567000089\"}", 200);
        LocalDate start = today.minusDays(40);
        LocalDate due = start.getDayOfMonth() > 28 ? start.withDayOfMonth(28) : start;
        sql(company, "update subscription set next_invoice_on = '" + due + "'");

        List<String> numbers = tenants.execute(company.companyId(), subscriptions::issueDueInvoices);
        assertThat(numbers).hasSize(2).allSatisfy(n -> assertThat(n).matches("TH-\\d{4}-\\d{6}"));
        assertThat(tenants.execute(company.companyId(), subscriptions::issueDueInvoices)).isEmpty();

        JsonNode invoices = send(company, get("/api/v1/subscription/invoices"), null, 200);
        assertThat(invoices).hasSize(2);
        JsonNode latest = invoices.path(0);
        assertThat(latest.path("amountExclTax").decimalValue()).isEqualByComparingTo("490.00");
        assertThat(latest.path("taxAmount").decimalValue()).isEqualByComparingTo("98.00");
        assertThat(latest.path("amountInclTax").decimalValue()).isEqualByComparingTo("588.00");
        assertThat(latest.path("billingName").asString()).isEqualTo("Facturée SA");
        message(company.email(), "Facture " + numbers.getFirst());

        // La facture d'une autre entreprise reste introuvable.
        Tenant other = registerCompany("Curieuse");
        send(other, get("/api/v1/subscription/invoices/" + latest.path("id").asString()), null, 404);
    }

    @Test
    void quotaAlertsAreSentOncePerThreshold() throws Exception {
        Tenant company = registerCompany("Alertée");
        choose(company, "ESSENTIEL", 200);
        for (int i = 1; i <= 4; i++) {
            publishedOffer(company, "Offre " + i);
        }

        tenants.run(company.companyId(), alerts::check);
        message(company.email(), "Forfait Essentiel : 80 %");
        tenants.run(company.companyId(), alerts::check);
        publishedOffer(company, "Offre 5");
        tenants.run(company.companyId(), alerts::check);
        message(company.email(), "Forfait Essentiel : 100 %");
        assertThat(subjects(company.email())).filteredOn(s -> s.startsWith("Forfait Essentiel")).hasSize(2);
    }

    @Test
    void theServiceAdministratorSuspendsInvoicesAndSupportsWithATrace() throws Exception {
        Tenant company = registerCompany("Console Cliente");
        choose(company, "CROISSANCE", 200);
        sql(company, "update subscription set next_invoice_on = current_date");
        tenants.execute(company.companyId(), subscriptions::issueDueInvoices);
        JsonNode offer = publishedOffer(company, "Poste suivi");
        Tenant admin = platformAdmin();
        String path = "/api/v1/platform/companies/" + company.companyId();

        JsonNode row = send(admin, get("/api/v1/platform/companies?query=console cliente"), null, 200)
                .path("items").path(0);
        assertThat(row.path("planCode").asString()).isEqualTo("CROISSANCE");
        assertThat(row.path("usage").path("offers").asInt()).isEqualTo(1);
        assertThat(row.path("unpaid").decimalValue()).isEqualByComparingTo("1788.00");

        // Suspension : plus de candidature ni de publication, le choix d'un forfait est bloqué.
        send(admin, put(path + "/subscription"), "{\"status\":\"SUSPENDED\",\"reason\":\"Impayé\"}", 200);
        String offerUrl = "/api/v1/public/companies/" + company.slug() + "/offers/" + offer.path("slug").asString();
        assertThat(send(null, get(offerUrl), null, 200).path("acceptingApplications").asBoolean()).isFalse();
        var refused = apply(company.slug(), offer.path("slug").asString(),
                form(offer, "Omar", "omar.a@exemple.ma", "yes"), PDF);
        assertThat(refused.getContentAsString()).contains("applications.paused");
        assertThat(publish(company, draft(company, "Autre"), 409).path("code").asString())
                .isEqualTo("subscription.suspended");
        choose(company, "ESSENTIEL", 409);

        send(admin, put(path + "/subscription"), "{\"status\":\"ACTIVE\",\"reason\":\"Paiement reçu\"}", 200);
        assertThat(send(null, get(offerUrl), null, 200).path("acceptingApplications").asBoolean()).isTrue();
        String invoice = send(admin, get(path), null, 200).path("invoices").path(0).path("id").asString();
        JsonNode paid = send(admin, post(path + "/invoices/" + invoice + "/payment"),
                "{\"paidOn\":\"" + today + "\",\"reference\":\"VIR-42\"}", 200);
        assertThat(paid.path("status").asString()).isEqualTo("PAID");
        send(admin, post(path + "/invoices/" + invoice + "/cancel"), "{\"reason\":\"Erreur\"}", 409);

        // Support : lecture seule, fichiers fermés, tout est tracé chez l'entreprise.
        assertThat(apply(company.slug(), offer.path("slug").asString(),
                form(offer, "Nadia", "nadia.k@exemple.ma", "yes"), PDF).getStatus()).isEqualTo(202);
        JsonNode session = send(admin, post(path + "/support-session"),
                "{\"reason\":\"Ticket 128 : offre invisible\"}", 200);
        Tenant support = new Tenant(company.companyId(), company.slug(), admin.adminId(), admin.email(),
                session.path("accessToken").asString(), null);
        assertThat(send(support, get("/api/v1/offers"), null, 200).path("items")).hasSize(2);
        String applications = "/api/v1/offers/" + offer.path("id").asString() + "/applications";
        String application = send(support, get(applications), null, 200).path("applications").path(0).path("id")
                .asString();
        JsonNode detail = send(support, get("/api/v1/applications/" + application), null, 200);
        send(support, get("/api/v1/applications/" + application + "/documents/"
                + detail.path("cvDocumentId").asString() + "/link"), null, 403);
        JsonNode write = send(support, post("/api/v1/offers/" + offer.path("id").asString() + "/close"), null, 403);
        assertThat(write.path("code").asString()).isEqualTo("support.read_only");

        JsonNode journal = send(company, get("/api/v1/audit-events?size=100"), null, 200);
        assertThat(journal.path("items"))
                .filteredOn(e -> e.path("action").asString().equals("support.viewed"))
                .isNotEmpty()
                .allSatisfy(e -> assertThat(e.path("actorType").asString()).isEqualTo("SUPPORT"));
        assertThat(journal.path("items").toString()).contains("support.session_opened", "Ticket 128",
                "subscription.adjusted", "invoice.paid");
        message(company.email(), "Accès du support TalentHub");
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(
                send(admin, get("/api/v1/platform/audit-events?size=100"), null, 200).toString())
                .contains("platform.subscription_adjusted", "platform.invoice_paid", "support.session_opened"));
    }

    @Test
    void thePlanCatalogueIsManagedByTheServiceAdministrator() throws Exception {
        Tenant admin = platformAdmin();
        JsonNode plans = send(admin, get("/api/v1/platform/plans"), null, 200);
        assertThat(plans).extracting(p -> p.path("code").asString())
                .containsExactly("ESSENTIEL", "CROISSANCE", "ENTREPRISE");

        Map<String, Object> entreprise = Map.of("name", "Entreprise", "monthlyPrice", 4900,
                "maxMonthlyApplications", 10000, "active", true);
        JsonNode updated = send(admin, put("/api/v1/platform/plans/ENTREPRISE"), json.writeValueAsString(entreprise),
                200);
        assertThat(updated.path("maxUsers").isNull()).isTrue();
    }

    private JsonNode choose(Tenant company, String plan, int status) throws Exception {
        return send(company, put("/api/v1/subscription/plan"), "{\"planCode\":\"" + plan + "\"}", status);
    }

    private String draft(Tenant company, String title) throws Exception {
        String body = """
                {"title":%s,"description":"Description","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI"}""".formatted(json.writeValueAsString(title));
        return send(company, post("/api/v1/offers"), body, 201).path("id").asString();
    }

    private JsonNode publish(Tenant company, String offer, int status) throws Exception {
        return send(company, post("/api/v1/offers/" + offer + "/publish"), null, status);
    }

    private JsonNode createUser(Tenant company, String name, int status) throws Exception {
        String email = name + "-" + company.companyId().toString().substring(24) + "@exemple.ma";
        return send(company, post("/api/v1/users"), json.writeValueAsString(Map.of("email", email,
                "fullName", "Membre " + name, "role", "RECRUITER", "password", "motdepasse-123")), status);
    }

    private void sql(Tenant company, String statement) {
        tenants.run(company.companyId(), () -> assertThat(jdbc.sql(statement).update()).isEqualTo(1));
    }
}

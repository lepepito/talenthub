package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.compliance.domain.PrivacyService;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** Tableaux de bord (E4) : des chiffres exacts, que la purge de conservation ne change pas (§12). */
class DashboardIT extends IntegrationTest {

    @Autowired
    private TenantScope tenantScope;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PrivacyService privacy;

    @Test
    void figuresFollowTheApplicationsAndSurviveTheRetentionPurge() throws Exception {
        Tenant company = registerCompany("Atlas Pilotage");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String offerId = offer.path("id").asString();
        apply(company, offer, "Amine", "linkedin", "yes");
        apply(company, offer, "Badr", "rekrute", "yes");
        apply(company, offer, "Chaima", null, "yes");
        apply(company, offer, "Dina", null, "no");
        Map<String, String> ids = new HashMap<>();
        send(company, get("/api/v1/offers/" + offerId + "/applications"), null, 200).path("applications")
                .forEach(a -> ids.put(a.path("firstName").asString(), a.path("id").asString()));
        List<String> stages = new ArrayList<>();
        send(company, get("/api/v1/offers/" + offerId + "/pipeline"), null, 200)
                .forEach(s -> stages.add(s.path("id").asString()));

        move(company, ids.get("Amine"), stages.get(3));
        move(company, ids.get("Amine"), stages.get(5));
        move(company, ids.get("Badr"), stages.get(1));
        send(company, post("/api/v1/applications/reject"), body(Map.of("ids", List.of(ids.get("Dina")), "reason",
                "NOT_A_FIT", "sendEmail", false)), 200);

        // Les dates sont reculées pour obtenir des durées connues : candidatures il y a 20 jours.
        tenantScope.run(company.companyId(), () -> {
            jdbc.sql("update offer set published_at = now() - interval '30 days' where id = :id")
                    .param("id", UUID.fromString(offerId)).update();
            jdbc.sql("update job_application set applied_at = now() - interval '20 days' where offer_id = :id")
                    .param("id", UUID.fromString(offerId)).update();
            visit(ids.get("Amine"), stages.get(0), 20, 16);
            visit(ids.get("Amine"), stages.get(3), 16, 6);
            visit(ids.get("Amine"), stages.get(5), 6, null);
            visit(ids.get("Badr"), stages.get(0), 20, 18);
            visit(ids.get("Badr"), stages.get(1), 18, null);
            visit(ids.get("Chaima"), stages.get(0), 20, null);
            visit(ids.get("Dina"), stages.get(0), 20, 19);
            firstResponse(ids.get("Amine"), 19);
            firstResponse(ids.get("Badr"), 18);
            firstResponse(ids.get("Dina"), 19);
        });
        LocalDate spentOn = LocalDate.now(ZoneId.of("Africa/Casablanca")).minusDays(10);
        expense(company, "Sponsorisation LinkedIn", 1200, "SOCIAL_NETWORK", spentOn);
        expense(company, "Annonce Rekrute", 3000, "JOB_BOARD", spentOn);
        String common = expense(company, "Salon étudiant", 500, null, spentOn);

        JsonNode dashboard = send(company, get("/api/v1/dashboard"), null, 200);
        JsonNode kpis = dashboard.path("kpis");
        assertThat(kpis.path("received").asInt()).isEqualTo(4);
        assertThat(kpis.path("hired").asInt()).isEqualTo(1);
        assertThat(kpis.path("daysToHire").asDouble()).isEqualTo(24.0);
        assertThat(kpis.path("daysFromApplication").asDouble()).isEqualTo(14.0);
        assertThat(kpis.path("cost").asInt()).isEqualTo(4700);
        assertThat(kpis.path("costPerHire").asInt()).isEqualTo(4700);
        assertThat(kpis.path("firstResponseDays").asDouble()).isEqualTo(1.3);
        assertThat(kpis.path("unanswered").asInt()).isEqualTo(1);
        assertThat(dashboard.path("previous").path("received").asInt()).isZero();
        assertThat(dashboard.path("previous").path("daysToHire").isNull()).isTrue();

        // Toutes offres : grandes phases.
        assertThat(dashboard.path("funnel")).extracting(s -> s.path("key").asString() + " " + s.path("count").asInt())
                .containsExactly("RECEIVED 4", "SCREENED 2", "INTERVIEW 1", "OFFER 1", "HIRED 1");
        assertThat(dashboard.path("sources")).extracting(s -> s.path("source").asString() + " "
                + s.path("applications").asInt() + " " + s.path("interviews").asInt() + " " + s.path("hires").asInt())
                .containsExactly("SOCIAL_NETWORK 1 1 1", "CAREER_SITE 2 0 0", "JOB_BOARD 1 0 0");
        assertThat(dashboard.path("sources").path(0).path("costPerHire").asInt()).isEqualTo(1200);
        assertThat(dashboard.path("sources").path(2).path("costPerHire").isNull()).isTrue();
        assertThat(sum(dashboard.path("activity"), "received")).isEqualTo(4);
        assertThat(sum(dashboard.path("activity"), "hired")).isEqualTo(1);
        assertThat(dashboard.path("bucket").asString()).isEqualTo("WEEK");

        // Une offre : ses propres étapes, et le temps passé dans chacune.
        JsonNode byOffer = send(company, get("/api/v1/dashboard?offerId=" + offerId), null, 200);
        assertThat(byOffer.path("funnel")).extracting(s -> s.path("count").asInt()).containsExactly(4, 2, 1, 1, 1, 1);
        JsonNode screening = byOffer.path("stages").path(0);
        assertThat(screening.path("completed").asInt()).isEqualTo(3);
        assertThat(screening.path("averageDays").asDouble()).isEqualTo(2.3);
        assertThat(screening.path("medianDays").asDouble()).isEqualTo(2.0);
        assertThat(screening.path("waiting").asInt()).isEqualTo(1);
        assertThat(screening.path("waitingDays").asDouble()).isEqualTo(20.0);
        assertThat(byOffer.path("stages")).hasSize(5);

        // Charge : un entretien à venir et un avis demandé pour Lina.
        Member lina = member(company, "Lina Chraibi", "RECRUITER");
        String interview = send(company, post("/api/v1/applications/" + ids.get("Badr") + "/interviews"),
                body(Map.of("participants", List.of(Map.of("userId", lina.id(), "mandatory", true)), "mode",
                        "PHONE", "durationMinutes", 30, "slots",
                        List.of(Instant.now().plus(7, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS)))), 201)
                .path("id").asString();
        tenantScope.run(company.companyId(), () -> jdbc
                .sql("update interview set status = 'CONFIRMED', starts_at = now() + interval '2 days', "
                        + "ends_at = now() + interval '2 days 30 minutes' where id = :id")
                .param("id", UUID.fromString(interview)).update());
        send(company, post("/api/v1/applications/" + ids.get("Chaima") + "/evaluations/" + stages.get(0)
                + "/requests"), body(Map.of("userIds", List.of(lina.id()))), 200);
        JsonNode team = send(company, get("/api/v1/dashboard"), null, 200).path("recruiters");
        JsonNode admin = row(team, company.adminId());
        assertThat(admin.path("openOffers").asInt()).isEqualTo(1);
        assertThat(admin.path("activeApplications").asInt()).isEqualTo(2);
        assertThat(admin.path("unanswered").asInt()).isEqualTo(1);
        assertThat(admin.path("hires").asInt()).isEqualTo(1);
        JsonNode recruiter = row(team, lina.id());
        assertThat(recruiter.path("upcomingInterviews").asInt()).isEqualTo(1);
        assertThat(recruiter.path("pendingEvaluations").asInt()).isEqualTo(1);
        assertThat(recruiter.path("activeApplications").asInt()).isZero();

        // Une candidature rouverte repart dans l'étape, avec un nouveau passage.
        send(company, post("/api/v1/applications/" + ids.get("Dina") + "/reopen"), null, 204);
        List<Map<String, Object>> visits = tenantScope.execute(company.companyId(), () -> jdbc
                .sql("select left_at from stage_visit where application_id = :id order by entered_at")
                .param("id", UUID.fromString(ids.get("Dina"))).query().listOfRows());
        assertThat(visits).hasSize(2);
        assertThat(visits.get(1).get("left_at")).isNull();

        // Le responsable d'une offre ne voit que les siennes, sans les dépenses ni la charge.
        Member karim = member(company, "Karim Idrissi", "HIRING_MANAGER");
        JsonNode none = send(karim.session(), get("/api/v1/dashboard"), null, 200);
        assertThat(none.path("kpis").path("received").asInt()).isZero();
        assertThat(none.path("kpis").path("cost").isNull()).isTrue();
        assertThat(none.path("recruiters").isNull()).isTrue();
        send(karim.session(), get("/api/v1/dashboard?offerId=" + offerId), null, 404);
        send(karim.session(), get("/api/v1/expenses?from=2026-01-01&to=2030-01-01"), null, 403);
        tenantScope.run(company.companyId(), () -> jdbc.sql("update offer set manager_id = :user where id = :id")
                .param("user", karim.id()).param("id", UUID.fromString(offerId)).update());
        JsonNode mine = send(karim.session(), get("/api/v1/dashboard?offerId=" + offerId), null, 200);
        assertThat(mine.path("kpis").path("received").asInt()).isEqualTo(4);
        assertThat(mine.path("sources").path(0).path("cost").isNull()).isTrue();

        // La purge de conservation efface les personnes, pas les statistiques.
        JsonNode before = send(company, get("/api/v1/dashboard"), null, 200);
        TenantContext.run(company.companyId(), () -> assertThat(privacy.purge(Instant.now().plus(800, ChronoUnit.DAYS)))
                .isEqualTo(4));
        JsonNode after = send(company, get("/api/v1/dashboard"), null, 200);
        for (String figure : List.of("received", "hired", "daysToHire", "daysFromApplication", "costPerHire",
                "firstResponseDays")) {
            assertThat(after.path("kpis").path(figure)).as(figure).isEqualTo(before.path("kpis").path(figure));
        }
        assertThat(after.path("funnel")).isEqualTo(before.path("funnel"));
        assertThat(after.path("sources")).isEqualTo(before.path("sources"));
        assertThat(after.path("activity")).isEqualTo(before.path("activity"));

        // Les dépenses se corrigent ; la période doit avoir un sens.
        send(company, delete("/api/v1/expenses/" + common), null, 204);
        send(company, delete("/api/v1/expenses/" + common), null, 404);
        assertThat(send(company, get("/api/v1/dashboard"), null, 200).path("kpis").path("cost").asInt())
                .isEqualTo(4200);
        assertThat(send(company, get("/api/v1/dashboard?from=2026-05-02&to=2026-05-01"), null, 400)
                .path("code").asString()).isEqualTo("dashboard.invalid_period");
        send(company, get("/api/v1/dashboard?from=2020-01-01&to=2026-05-01"), null, 400);
    }

    @Test
    void aLongPeriodIsGroupedByMonth() throws Exception {
        Tenant company = registerCompany("Atlas Année");
        LocalDate today = LocalDate.now(ZoneId.of("Africa/Casablanca"));
        JsonNode dashboard = send(company,
                get("/api/v1/dashboard?from=" + today.minusDays(364) + "&to=" + today), null, 200);
        assertThat(dashboard.path("bucket").asString()).isEqualTo("MONTH");
        assertThat(dashboard.path("activity").size()).isBetween(12, 13);
        assertThat(dashboard.path("kpis").path("received").asInt()).isZero();
        assertThat(dashboard.path("kpis").path("costPerHire").isNull()).isTrue();
        assertThat(dashboard.path("funnel")).extracting(s -> s.path("count").asInt()).containsOnly(0);
        send(company, put("/api/v1/company"), """
                {"name":"Atlas Année","defaultLocale":"fr","timezone":"Asia/Tokyo","brandColor":"#2B45D4",
                 "retentionMonths":12}""", 200);
        send(company, get("/api/v1/dashboard"), null, 200);
    }

    private record Member(UUID id, Tenant session) {
    }

    private Member member(Tenant company, String name, String role) throws Exception {
        String email = "membre-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        String id = send(company, post("/api/v1/users"), body(Map.of("email", email, "fullName", name, "role", role,
                "password", "motdepasse-123")), 201).path("id").asString();
        String token = send(null, post("/api/v1/auth/login"),
                body(Map.of("email", email, "password", "motdepasse-123")), 200).path("accessToken").asString();
        return new Member(UUID.fromString(id),
                new Tenant(company.companyId(), company.slug(), UUID.fromString(id), email, token, null));
    }

    private void apply(Tenant company, JsonNode offer, String firstName, String source, String answer)
            throws Exception {
        Map<String, Object> form = new LinkedHashMap<>(form(offer, firstName,
                firstName.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma", answer));
        form.put("source", source);
        // Un téléphone différent par personne, sinon elles seraient signalées comme doublons.
        form.put("phone", "06 00 00 00 " + (10 + firstName.charAt(0) % 80));
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
    }

    private void move(Tenant company, String application, String stage) throws Exception {
        send(company, post("/api/v1/applications/move"),
                body(Map.of("ids", List.of(application), "stageId", stage)), 200);
    }

    private void visit(String application, String stage, int entered, Integer left) {
        assertThat(jdbc.sql("update stage_visit set entered_at = now() - make_interval(days => :entered), "
                        + "left_at = now() - make_interval(days => CAST(:left AS integer)) "
                        + "where application_id = :application and stage_id = :stage")
                .param("entered", entered)
                .param("left", left)
                .param("application", UUID.fromString(application))
                .param("stage", UUID.fromString(stage))
                .update()).isEqualTo(1);
    }

    private void firstResponse(String application, int daysAgo) {
        assertThat(jdbc.sql("update application_event set created_at = now() - make_interval(days => :days) "
                        + "where application_id = :application and actor_id is not null")
                .param("days", daysAgo)
                .param("application", UUID.fromString(application))
                .update()).isPositive();
    }

    private String expense(Tenant company, String label, int amount, String source, LocalDate spentOn)
            throws Exception {
        Map<String, Object> expense = new LinkedHashMap<>();
        expense.put("label", label);
        expense.put("amount", amount);
        expense.put("source", source);
        expense.put("spentOn", spentOn.toString());
        return send(company, post("/api/v1/expenses"), body(expense), 201).path("id").asString();
    }

    private static JsonNode row(JsonNode team, UUID user) {
        for (JsonNode row : team) {
            if (row.path("userId").asString().equals(user.toString())) {
                return row;
            }
        }
        throw new AssertionError("Personne absente : " + team);
    }

    private static int sum(JsonNode points, String field) {
        int total = 0;
        for (JsonNode point : points) {
            total += point.path(field).asInt();
        }
        return total;
    }

    private String body(Object value) {
        return json.writeValueAsString(value);
    }
}

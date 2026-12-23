package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipInputStream;
import ma.talenthub.compliance.domain.PrivacyService;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** Droits des candidats et durée de conservation (E2), journal d'audit (E3). */
class PrivacyIT extends IntegrationTest {

    @Autowired
    private PrivacyService privacy;
    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private FileStorage storage;

    @Test
    void theCandidateGetsACopyThenHasEverythingErasedThroughALinkSentByEmail() throws Exception {
        Tenant company = registerCompany("Atlas Données");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String email = email("salma");
        Map<String, Object> form = form(offer, "Salma", email, "yes");
        form.put("coverLetter", "J'habite à Safi et je cherche un poste stable.");
        form.put("talentPool", true);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
        JsonNode card = board(company, offer).path("applications").path(0);
        String application = card.path("id").asString();
        String candidate = card.path("candidateId").asString();
        String tracking = linkToken(email, "Votre candidature au poste", "/suivi/");

        JsonNode view = send(null, get("/api/v1/public/tracking/" + tracking), null, 200);
        assertThat(view.path("talentPool").asBoolean()).isTrue();
        send(null, post("/api/v1/public/tracking/" + tracking + "/talent-pool/withdraw"), null, 204);
        assertThat(send(null, get("/api/v1/public/tracking/" + tracking), null, 200).path("talentPool").asBoolean())
                .isFalse();

        // La copie : le lien de suivi ne suffit pas, le lien arrive à l'adresse du candidat.
        send(null, post("/api/v1/public/tracking/" + tracking + "/data-link"), "{\"request\":\"EXPORT\"}", 202);
        String export = linkToken(email, "Vos données chez", "/mes-donnees/");
        JsonNode request = send(null, get("/api/v1/public/data/" + export), null, 200);
        assertThat(request.path("request").asString()).isEqualTo("EXPORT");
        assertThat(request.path("firstName").asString()).isEqualTo("Salma");
        // Un lien de copie ne permet pas d'effacer.
        send(null, post("/api/v1/public/data/" + export + "/erasure"), null, 404);
        var file = mvc.perform(get("/api/v1/public/data/" + export + "/file")).andReturn().getResponse();
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(file.getContentType()).isEqualTo("application/zip");
        Map<String, byte[]> entries = unzip(file.getContentAsByteArray());
        assertThat(entries.keySet()).contains("donnees.json", "documents/1-cv.pdf");
        assertThat(entries.get("documents/1-cv.pdf")).isEqualTo(PDF);
        JsonNode data = read(new String(entries.get("donnees.json"), StandardCharsets.UTF_8));
        assertThat(data.path("identite").path("fiches").path(0).path("email").asString()).isEqualTo(email);
        assertThat(data.path("candidatures").path(0).path("lettreDeMotivation").asString()).contains("Safi");
        assertThat(data.path("candidatures").path(0).path("reponses").path(0).path("reponse").asString())
                .isEqualTo("yes");
        assertThat(data.path("consentements")).hasSize(2);
        assertThat(data.path("messages").path("recus")).isNotEmpty();

        List<String> keys = tenantScope.execute(company.companyId(), () -> jdbc
                .sql("select storage_key from candidate_document where candidate_id = :id")
                .param("id", UUID.fromString(candidate)).query(String.class).list());
        assertThat(keys).hasSize(1);

        // La suppression, confirmée par e-mail.
        send(null, post("/api/v1/public/tracking/" + tracking + "/data-link"), "{\"request\":\"ERASURE\"}", 202);
        String erasure = linkToken(email, "Confirmez la suppression", "/mes-donnees/");
        send(null, post("/api/v1/public/data/" + erasure + "/erasure"), null, 204);

        assertThat(send(null, get("/api/v1/public/data/" + erasure), null, 200).path("done").asBoolean()).isTrue();
        assertThat(mvc.perform(get("/api/v1/public/data/" + export + "/file")).andReturn().getResponse()
                .getStatus()).isEqualTo(409);
        // Les liens de suivi ne mènent plus nulle part.
        send(null, get("/api/v1/public/tracking/" + tracking), null, 404);

        JsonNode after = board(company, offer);
        assertThat(after.path("applications")).isEmpty();
        assertThat(after.path("anonymized").asInt()).isEqualTo(1);
        JsonNode detail = send(company, get("/api/v1/applications/" + application), null, 200);
        assertThat(detail.path("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(detail.path("candidate").path("anonymized").asBoolean()).isTrue();
        assertThat(detail.path("candidate").path("email").isNull()).isTrue();
        assertThat(detail.path("coverLetter").isNull()).isTrue();
        assertThat(detail.path("answers")).isEmpty();
        assertThat(detail.path("documents")).isEmpty();
        assertThat(detail.path("messages")).isEmpty();
        assertThat(detail.toString()).doesNotContain("Salma", email, "Safi et");
        // Le fichier chiffré disparaît du stockage.
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> TenantContext.run(company.companyId(),
                () -> assertThat(catchRuntime(() -> storage.get(keys.getFirst()))).isTrue()));

        // Une nouvelle candidature avec la même adresse crée une fiche neuve.
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        JsonNode again = board(company, offer).path("applications").path(0);
        assertThat(again.path("candidateId").asString()).isNotEqualTo(candidate);

        // Journal d'audit : les actions, sans adresse réseau pour les visiteurs anonymes.
        JsonNode events = send(company, get("/api/v1/audit-events?entityId=" + candidate + "&size=50"), null, 200);
        assertThat(events.path("items")).extracting(e -> e.path("action").asString())
                .contains("consent.withdrawn", "candidate.data_requested", "candidate.data_downloaded",
                        "candidate.anonymized");
        assertThat(events.path("items")).filteredOn(e -> e.path("actorType").asString().equals("ANONYMOUS"))
                .isNotEmpty()
                .allSatisfy(e -> assertThat(e.path("ip").isNull()).isTrue());
    }

    @Test
    void theRetentionPurgeKeepsTheStatisticsAndOnlyErasesInactivePeople() throws Exception {
        Tenant company = registerCompany("Atlas Conservation");
        send(company, put("/api/v1/company"), """
                {"name":"Atlas Conservation","defaultLocale":"fr","timezone":"Africa/Casablanca",
                 "brandColor":"#2B45D4","retentionMonths":12}""", 200);
        JsonNode offer = publishedOffer(company, "Comptable");
        for (String name : List.of("Nadia", "Youssef")) {
            assertThat(apply(company.slug(), offer.path("slug").asString(),
                    form(offer, name, email(name.toLowerCase()), name.equals("Nadia") ? "yes" : "no"), PDF)
                    .getStatus()).isEqualTo(202);
        }
        JsonNode cards = board(company, offer).path("applications");
        String youssef = cards.path(0).path("firstName").asString().equals("Youssef")
                ? cards.path(0).path("id").asString() : cards.path(1).path("id").asString();
        send(company, post("/api/v1/applications/reject"),
                "{\"ids\":[\"%s\"],\"reason\":\"NOT_A_FIT\",\"sendEmail\":false}".formatted(youssef), 200);
        String counts = "/api/v1/applications/counts?offerIds=" + offer.path("id").asString();
        JsonNode before = send(company, get(counts), null, 200);

        // Rien n'est encore à échéance, même si la personne est annoncée à l'approche.
        Instant now = Instant.now();
        assertThat(purge(company, now.plus(300, ChronoUnit.DAYS))).isZero();
        assertThat(send(company, get("/api/v1/compliance/retention"), null, 200).path("expiringSoon")).isEmpty();
        send(company, post("/api/v1/compliance/retention/run"), null, 200);

        assertThat(purge(company, now.plus(400, ChronoUnit.DAYS))).isEqualTo(2);

        assertThat(send(company, get(counts), null, 200)).isEqualTo(before);
        JsonNode after = board(company, offer);
        assertThat(after.path("applications")).isEmpty();
        assertThat(after.path("anonymized").asInt()).isEqualTo(2);
        assertThat(send(company, get("/api/v1/compliance/retention"), null, 200).path("erased").asInt())
                .isEqualTo(2);
        JsonNode rejected = send(company, get("/api/v1/applications/" + youssef), null, 200);
        assertThat(rejected.path("status").asString()).isEqualTo("REJECTED");
        assertThat(rejected.path("rejectionReason").asString()).isEqualTo("NOT_A_FIT");
        // Purger deux fois ne change rien.
        assertThat(purge(company, now.plus(400, ChronoUnit.DAYS))).isZero();
    }

    @Test
    void onlyAnAdministratorErasesAndExportsAreLogged() throws Exception {
        Tenant company = registerCompany("Atlas Demandes");
        JsonNode offer = publishedOffer(company, "Designer");
        String email = email("lina");
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Lina", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        String candidate = board(company, offer).path("applications").path(0).path("candidateId").asString();
        String recruiter = email("omar");
        send(company, post("/api/v1/users"), json.writeValueAsString(Map.of("email", recruiter, "fullName", "Omar",
                "role", "RECRUITER", "password", "motdepasse-123")), 201);
        String token = send(null, post("/api/v1/auth/login"), json.writeValueAsString(Map.of("email", recruiter,
                "password", "motdepasse-123")), 200).path("accessToken").asString();
        Tenant omar = new Tenant(company.companyId(), company.slug(), null, recruiter, token, null);

        var file = mvc.perform(as(omar, get("/api/v1/candidates/" + candidate + "/export"))).andReturn().getResponse();
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(unzip(file.getContentAsByteArray())).containsKey("donnees.json");
        send(omar, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 403);
        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);

        JsonNode events = send(company, get("/api/v1/audit-events?entityId=" + candidate + "&size=50"), null, 200);
        assertThat(events.path("items")).extracting(e -> e.path("action").asString())
                .containsOnlyOnce("candidate.anonymized")
                .contains("candidate.exported");
    }

    @Test
    void anErasureSucceedsWhileABackgroundTaskIsWritingTheSameRows() throws Exception {
        Tenant company = registerCompany("Atlas Concurrence");
        JsonNode offer = publishedOffer(company, "Analyste");
        String email = email("nora");
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Nora", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        JsonNode card = board(company, offer).path("applications").path(0);
        UUID application = UUID.fromString(card.path("id").asString());
        String candidate = card.path("candidateId").asString();

        try (Connection task = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword())) {
            // Les traitements de la candidature terminés, plus rien d'autre n'écrit dans ces lignes.
            await().atMost(Duration.ofSeconds(30)).until(() -> count(task, "select count(*) from background_job "
                    + "where tenant_id = '" + company.companyId() + "' and (status = 'RUNNING' "
                    + "or status = 'PENDING' and run_after <= now())") == 0);
            task.setAutoCommit(false);
            // Comme une tâche de fond : la candidature et son e-mail modifiés, pas encore validés.
            try (Statement statement = task.createStatement()) {
                statement.executeUpdate("update message set version = version + 1 where application_id = '"
                        + application + "'");
                statement.executeUpdate("update job_application set version = version + 1 where id = '"
                        + application + "'");
            }
            CompletableFuture<Void> erasure = CompletableFuture.runAsync(() -> erase(company, candidate));
            // L'effacement bute sur ces lignes ; la tâche valide alors la première.
            await().atMost(Duration.ofSeconds(30)).until(() -> count(task, "select count(*) from pg_locks l "
                    + "where not l.granted and pg_backend_pid() = any(pg_blocking_pids(l.pid))") > 0);
            task.commit();
            erasure.get(30, TimeUnit.SECONDS);
        }

        JsonNode detail = send(company, get("/api/v1/applications/" + application), null, 200);
        assertThat(detail.path("candidate").path("anonymized").asBoolean()).isTrue();
        assertThat(detail.path("messages")).isEmpty();
    }

    private void erase(Tenant company, String candidate) {
        try {
            send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static long count(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private JsonNode board(Tenant company, JsonNode offer) throws Exception {
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200);
    }

    private int purge(Tenant company, Instant now) {
        int[] erased = new int[1];
        TenantContext.run(company.companyId(), () -> erased[0] = privacy.purge(now));
        return erased[0];
    }

    private static boolean catchRuntime(Runnable action) {
        try {
            action.run();
            return false;
        } catch (RuntimeException e) {
            return true;
        }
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

    private static String email(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
    }
}

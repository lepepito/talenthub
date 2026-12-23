package ma.talenthub.charge;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Remplit une entreprise de test avec des millions de candidatures, en base et dans son index de
 * recherche, pour mesurer la recherche à l'échelle visée. Relançable : ce qui existe n'est pas doublé.
 *
 * <pre>mvn -q test-compile exec:java -Dcandidates=5000000</pre>
 * Après une interruption, {@code -Dfrom=2000000} reprend à ce numéro sans repasser sur le début.
 */
public final class Volume {

    private static final int BATCH = 2_000;
    private static final int THREADS = 2;

    private final JsonMapper json = new JsonMapper();
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private final Instant reference = Instant.now().truncatedTo(ChronoUnit.DAYS);

    private Api.Company company;
    private List<Api.Offer> offers;
    private final Map<UUID, UUID> firstStages = new LinkedHashMap<>();
    private String index;

    public static void main(String[] args) throws Exception {
        long count = Long.parseLong(System.getProperty("candidates", Config.env("CANDIDATES", "5000000")));
        new Volume().run(count);
    }

    private void run(long count) throws Exception {
        Api api = new Api();
        company = api.company("Charge Recherche", "recherche@charge.example.com");
        offers = api.publishedOffers(company, 20);
        // Au premier accès, l'application crée l'index de l'entreprise, avec son schéma.
        api.get(company.token(), "/search/candidates?size=1");
        index = search("GET", "/_cat/indices/talenthub-candidats-*-" + company.id() + "?format=json", null)
                .get(0).get("index").asString();
        // Marqué comme rempli : le worker n'a pas à le reconstruire à partir de la base.
        search("PUT", "/" + index + "/_mapping", "{\"_meta\":{\"filled\":true}}");

        long indexed = search("GET", "/" + index + "/_count", null).get("count").asLong();
        if (indexed >= count) {
            System.out.printf("Déjà %,d candidats indexés.%n", indexed);
            return;
        }
        try (Connection db = connect()) {
            readFirstStages(db);
        }
        search("PUT", "/" + index + "/_settings", "{\"index\":{\"refresh_interval\":\"-1\"}}");

        long started = System.nanoTime();
        load(count);
        System.out.printf("Chargement en %d s.%n", (System.nanoTime() - started) / 1_000_000_000);

        search("PUT", "/" + index + "/_settings", "{\"index\":{\"refresh_interval\":null}}");
        search("POST", "/" + index + "/_refresh", null);
        try (Connection db = connect(); Statement statement = db.createStatement()) {
            statement.execute("ANALYZE candidate");
            statement.execute("ANALYZE job_application");
        }
        JsonNode stats = search("GET", "/" + index + "/_stats/store,docs", null).get("_all").get("primaries");
        System.out.printf("Index %s : %,d documents, %.1f Go.%n", index, stats.get("docs").get("count").asLong(),
                stats.get("store").get("size_in_bytes").asLong() / 1e9);
    }

    private void load(long count) throws Exception {
        long from = Long.getLong("from", 0);
        AtomicLong next = new AtomicLong(from);
        AtomicLong done = new AtomicLong(from);
        long started = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        List<Future<?>> workers = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
            workers.add(pool.submit(() -> {
                try (Connection db = connect()) {
                    for (long start = next.getAndAdd(BATCH); start < count; start = next.getAndAdd(BATCH)) {
                        long to = Math.min(count, start + BATCH);
                        insert(db, start, to);
                        bulk(start, to);
                        long total = done.addAndGet(to - start);
                        if (total % (BATCH * 50L) == 0 || total == count) {
                            double rate = (total - from) / ((System.nanoTime() - started) / 1e9);
                            System.out.printf("%,d / %,d candidats, %,.0f/s, reste %d min%n", total, count, rate,
                                    Math.round((count - total) / rate / 60));
                        }
                    }
                }
                return null;
            }));
        }
        pool.shutdown();
        for (Future<?> worker : workers) {
            worker.get();
        }
    }

    private Connection connect() throws SQLException {
        Connection db = DriverManager.getConnection(Config.DB + "?reWriteBatchedInserts=true", Config.DB_USER,
                Config.DB_PASSWORD);
        // Les règles d'isolation s'appliquent aussi au propriétaire des tables.
        try (PreparedStatement statement = db.prepareStatement("SELECT set_config('app.tenant_id', ?, false)")) {
            statement.setString(1, company.id().toString());
            statement.executeQuery();
        }
        return db;
    }

    private void readFirstStages(Connection db) throws SQLException {
        try (PreparedStatement statement = db.prepareStatement("""
                SELECT DISTINCT ON (offer_id) offer_id, id FROM pipeline_stage
                WHERE tenant_id = ? AND offer_id IS NOT NULL ORDER BY offer_id, position""")) {
            statement.setObject(1, company.id());
            try (ResultSet stages = statement.executeQuery()) {
                while (stages.next()) {
                    firstStages.put(stages.getObject(1, UUID.class), stages.getObject(2, UUID.class));
                }
            }
        }
    }

    private void insert(Connection db, long from, long to) throws SQLException {
        db.setAutoCommit(false);
        try (PreparedStatement candidate = db.prepareStatement("""
                INSERT INTO candidate (id, tenant_id, first_name, last_name, email, email_normalized, phone, city,
                                       locale, updated_at, last_activity_at, created_at, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'fr', ?, ?, ?, 0) ON CONFLICT DO NOTHING""");
                PreparedStatement application = db.prepareStatement("""
                INSERT INTO job_application (id, tenant_id, offer_id, candidate_id, stage_id, status, source,
                                             knockout_status, locale, tracking_version, applied_at,
                                             stage_changed_at, updated_at, created_at, version, score, availability)
                VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, 'PASSED', 'fr', 1, ?, ?, ?, ?, 0, ?, ?)
                ON CONFLICT DO NOTHING""")) {
            for (long i = from; i < to; i++) {
                Profils.Person person = Profils.person(i);
                UUID candidateId = id("candidat", i);
                Timestamp applied = Timestamp.from(appliedAt(i));
                Api.Offer offer = offers.get((int) (i % offers.size()));
                Object[] row = {candidateId, company.id(), person.firstName(), person.lastName(), person.email(),
                        person.email(), person.phone(), person.city(), applied, applied, applied};
                set(candidate, row);
                candidate.addBatch();
                Object[] applicationRow = {id("candidature", i), company.id(), offer.id(), candidateId,
                        firstStages.get(offer.id()), source(i), applied, applied, applied, applied, person.score(),
                        person.availability()};
                set(application, applicationRow);
                application.addBatch();
            }
            candidate.executeBatch();
            application.executeBatch();
            db.commit();
        } finally {
            db.setAutoCommit(true);
        }
    }

    private void bulk(long from, long to) throws IOException, InterruptedException {
        StringBuilder body = new StringBuilder();
        for (long i = from; i < to; i++) {
            Profils.Person person = Profils.person(i);
            Instant applied = appliedAt(i);
            body.append("{\"index\":{\"_id\":\"").append(id("candidat", i)).append("\",\"version\":")
                    .append(applied.toEpochMilli()).append(",\"version_type\":\"external_gte\"}}\n");
            Map<String, Object> document = new LinkedHashMap<>();
            document.put("name", person.firstName() + " " + person.lastName());
            document.put("email", person.email());
            document.put("headline", person.headline());
            document.put("city", person.city());
            document.put("skills", person.skills());
            document.put("languages", person.languages());
            document.put("education", person.education());
            document.put("experienceMonths", person.experienceMonths());
            document.put("availability", person.availability());
            document.put("applicationId", id("candidature", i).toString());
            document.put("offerId", offers.get((int) (i % offers.size())).id().toString());
            document.put("applications", 1);
            document.put("lastAppliedAt", applied.toString());
            document.put("text", person.text());
            if (person.letter() != null) {
                document.put("letters", person.letter());
            }
            document.put("tags", person.tags());
            document.put("pools", List.of());
            body.append(json.writeValueAsString(document)).append('\n');
        }
        JsonNode response = search("POST", "/" + index + "/_bulk", body.toString());
        if (response.get("errors").asBoolean()) {
            for (JsonNode item : response.get("items")) {
                JsonNode error = item.get("index").get("error");
                if (error != null && !"version_conflict_engine_exception".equals(error.get("type").asString())) {
                    throw new IllegalStateException("Indexation refusée : " + error);
                }
            }
        }
    }

    /** Appel au moteur de recherche, patient quand il dit être saturé. */
    private JsonNode search(String method, String path, String body) throws IOException, InterruptedException {
        for (int attempt = 1;; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(Config.SEARCH + path))
                    .header("Content-Type", path.endsWith("_bulk") ? "application/x-ndjson" : "application/json")
                    .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                            : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429 && attempt < 10) {
                Thread.sleep(1_000L * attempt);
                continue;
            }
            if (response.statusCode() >= 300) {
                throw new IllegalStateException(method + " " + path + " : " + response.body());
            }
            return json.readTree(response.body());
        }
    }

    private Instant appliedAt(long i) {
        // Réparties sur les 18 derniers mois, dans la durée de conservation.
        long seconds = Long.remainderUnsigned(i * 0x9E3779B97F4A7C15L, 540L * 86_400);
        return reference.minusSeconds(seconds + 3_600);
    }

    private static String source(long i) {
        long roll = Long.remainderUnsigned(i * 0x2545F4914F6CDD1DL, 100);
        return roll < 55 ? "CAREER_SITE" : roll < 75 ? "JOB_BOARD" : roll < 85 ? "SOCIAL_NETWORK"
                : roll < 93 ? "REFERRAL" : roll < 98 ? "AGENCY" : "MANUAL";
    }

    /** Identifiant dérivé du numéro : le même en base et dans l'index, d'un lancement à l'autre. */
    private UUID id(String kind, long i) {
        try {
            ByteBuffer digest = ByteBuffer.wrap(MessageDigest.getInstance("MD5")
                    .digest((company.id() + ":" + kind + ":" + i).getBytes(StandardCharsets.UTF_8)));
            return new UUID(digest.getLong(), digest.getLong());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void set(PreparedStatement statement, Object[] values) throws SQLException {
        for (int k = 0; k < values.length; k++) {
            statement.setObject(k + 1, values[k]);
        }
    }
}

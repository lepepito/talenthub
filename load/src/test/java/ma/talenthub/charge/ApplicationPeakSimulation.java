package ma.talenthub.charge;

import static io.gatling.javaapi.http.HttpDsl.ByteArrayBodyPart;
import static io.gatling.javaapi.http.HttpDsl.StringBodyPart;
import static io.gatling.javaapi.core.CoreDsl.constantUsersPerSec;
import static io.gatling.javaapi.core.CoreDsl.global;
import static io.gatling.javaapi.core.CoreDsl.rampUsersPerSec;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import tools.jackson.databind.json.JsonMapper;

/**
 * Une pointe de candidatures (cahier des charges : 3 000 par minute), chacune avec son propre CV, puis
 * le temps que met le worker à tout analyser et classer. La plateforme doit tourner sans limite de débit
 * ({@code RATE_LIMIT_ENABLED=false}) : ces limites sont par adresse, et tout part d'ici.
 *
 * <p>{@code -Dpeak} : candidatures par seconde au sommet (50) ; {@code -Dduration} : secondes au sommet (60).
 */
public class ApplicationPeakSimulation extends Simulation {

    private static final int PEAK = Integer.getInteger("peak", 50);
    private static final int DURATION = Integer.getInteger("duration", 60);

    private final JsonMapper json = new JsonMapper();
    private final Api.Company company = new Api().company("Charge Candidatures", "candidatures@charge.example.com");
    private final List<Api.Offer> offers = new Api().publishedOffers(company, 5);
    /** Un numéro par candidature, différent d'un lancement à l'autre : jamais deux fois la même personne. */
    private final AtomicLong next = new AtomicLong(Instant.now().getEpochSecond() * 100_000);
    private final Instant started = Instant.now();

    {
        Iterator<Map<String, Object>> candidates = Stream.generate(this::candidate).iterator();
        ScenarioBuilder apply = scenario("Candidature").feed(candidates).exec(http("Candidature avec CV")
                .post("/api/v1/public/companies/" + company.slug() + "/offers/#{offer}/applications")
                .header("X-Requested-With", "talenthub")
                .asMultipartForm()
                .bodyPart(StringBodyPart("application", "#{application}").contentType("application/json"))
                .bodyPart(ByteArrayBodyPart("cv", "#{cv}").fileName("cv.pdf").contentType("application/pdf"))
                .check(status().is(202)));

        setUp(apply.injectOpen(
                        rampUsersPerSec(1).to(PEAK).during(Duration.ofSeconds(20)),
                        constantUsersPerSec(PEAK).during(Duration.ofSeconds(DURATION))))
                .protocols(http.baseUrl(Config.API))
                .assertions(global().failedRequests().count().is(0L),
                        global().responseTime().percentile(95.0).lt(2_000));
    }

    private Map<String, Object> candidate() {
        long i = next.getAndIncrement();
        Profils.Person person = Profils.person(i);
        Map<String, Object> application = Map.of("firstName", person.firstName(), "lastName", person.lastName(),
                "email", person.email(), "phone", person.phone(), "city", person.city(), "consent", true,
                "locale", "fr", "availability", person.availability());
        // Le texte arabe ne rentre pas dans la police du PDF : ces personnes déposent un CV en français.
        String cv = person.text().codePoints().anyMatch(c -> Character.UnicodeScript.of(c)
                == Character.UnicodeScript.ARABIC)
                ? person.firstName() + " " + person.lastName() + "\n" + person.headline() + "\n" + person.city()
                        + "\nCompétences : " + String.join(", ", person.skills()) + "\n" + person.email() + "\n"
                : person.text();
        return Map.of("offer", offers.get((int) (i % offers.size())).slug(), "application",
                json.writeValueAsString(application), "cv", PdfCv.of(cv));
    }

    /** Attend que le worker ait tout traité (analyse, score, accusés de réception) et dit en combien de temps. */
    @Override
    public void after() {
        try (Connection db = DriverManager.getConnection(Config.DB, Config.DB_USER, Config.DB_PASSWORD)) {
            try (PreparedStatement statement = db.prepareStatement("SELECT set_config('app.tenant_id', ?, false)")) {
                statement.setString(1, company.id().toString());
                statement.executeQuery();
            }
            Instant deadline = Instant.now().plus(Duration.ofMinutes(20));
            long waiting = count(db, "SELECT count(*) FROM background_job WHERE tenant_id = ? "
                    + "AND status IN ('PENDING', 'RUNNING') AND created_at >= ?");
            while (waiting > 0 && Instant.now().isBefore(deadline)) {
                System.out.printf("Worker : %,d tâches en attente%n", waiting);
                Thread.sleep(10_000);
                waiting = count(db, "SELECT count(*) FROM background_job WHERE tenant_id = ? "
                        + "AND status IN ('PENDING', 'RUNNING') AND created_at >= ?");
            }
            System.out.printf("Candidatures reçues : %,d ; notées : %,d ; tâches en échec : %,d ; "
                            + "tout traité %d s après le début de la pointe%s.%n",
                    count(db, "SELECT count(*) FROM job_application WHERE tenant_id = ? AND applied_at >= ?"),
                    count(db, "SELECT count(*) FROM job_application WHERE tenant_id = ? AND applied_at >= ? "
                            + "AND score IS NOT NULL"),
                    count(db, "SELECT count(*) FROM background_job WHERE tenant_id = ? AND status = 'FAILED' "
                            + "AND created_at >= ?"),
                    Duration.between(started, Instant.now()).toSeconds(), waiting > 0 ? " (délai dépassé)" : "");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private long count(Connection db, String sql) throws SQLException {
        try (PreparedStatement statement = db.prepareStatement(sql)) {
            statement.setObject(1, company.id());
            statement.setTimestamp(2, Timestamp.from(started));
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}

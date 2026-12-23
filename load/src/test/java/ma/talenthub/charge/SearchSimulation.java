package ma.talenthub.charge;

import static io.gatling.javaapi.core.CoreDsl.constantUsersPerSec;
import static io.gatling.javaapi.core.CoreDsl.global;
import static io.gatling.javaapi.core.CoreDsl.listFeeder;
import static io.gatling.javaapi.core.CoreDsl.scenario;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;

import io.gatling.javaapi.core.ScenarioBuilder;
import io.gatling.javaapi.core.Simulation;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Des recruteurs qui cherchent dans la CVthèque remplie par {@link Volume}. Objectif du cahier des
 * charges : 800 ms au plus, vérifié ici au 95e centile.
 *
 * <p>{@code -Drate} : recherches par seconde (3) ; {@code -Dduration} : secondes (180).
 */
public class SearchSimulation extends Simulation {

    private static final int RATE = Integer.getInteger("rate", 3);
    private static final int DURATION = Integer.getInteger("duration", 180);

    private static final List<Map<String, Object>> SEARCHES = searches();

    private final Api.Company company = new Api().company("Charge Recherche", "recherche@charge.example.com");

    {
        // Un moteur en service est « chaud » : les premières recherches après un démarrage ne comptent pas.
        Api api = new Api();
        for (int pass = 0; pass < 2; pass++) {
            SEARCHES.forEach(s -> api.get(company.token(), ((String) s.get("url")).substring("/api/v1".length())));
        }

        ScenarioBuilder recruiter = scenario("Recruteur").feed(listFeeder(SEARCHES).random())
                .exec(http("#{nom}").get("#{url}").header("Authorization", "Bearer " + company.token())
                        .check(status().is(200)));

        setUp(recruiter.injectOpen(constantUsersPerSec(RATE).during(Duration.ofSeconds(DURATION))))
                .protocols(http.baseUrl(Config.API).disableUrlEncoding().disableCaching())
                .assertions(global().failedRequests().count().is(0L),
                        global().responseTime().percentile(95.0).lt(800));
    }

    private static List<Map<String, Object>> searches() {
        List<Map<String, Object>> searches = new ArrayList<>();
        add(searches, "Sans critère", "");
        add(searches, "Un mot", "q=java", "q=comptable", "q=recrutement", "q=kubernetes", "q=developer",
                "q=" + encode("مهندس"));
        add(searches, "Plusieurs mots", "q=" + encode("java spring docker"),
                "q=" + encode("développeur react casablanca"), "q=" + encode("data python airflow"),
                "q=" + encode("comptable sage fiscalité"));
        add(searches, "Expression et exclusion", "q=" + encode("\"spring boot\" -php"),
                "q=" + encode("\"power bi\" excel"));
        add(searches, "Nom", "q=" + encode("Salma Bennani"), "q=Youss", "q=" + encode("El Amrani"));
        add(searches, "Filtres", "skill=Java&city=Casablanca&experience=CONFIRMED",
                "q=java&education=BAC5&availability=IMMEDIATE", "skill=React&language=en",
                "city=Rabat&city=Marrakech&experience=JUNIOR", "q=comptable&city=Safi");
        add(searches, "Page suivante", "q=java&page=3", "skill=Excel&page=10&size=50");
        return searches;
    }

    private static void add(List<Map<String, Object>> searches, String name, String... queries) {
        for (String query : queries) {
            searches.add(Map.of("nom", name, "url", "/api/v1/search/candidates" + (query.isEmpty() ? "" : "?")
                    + query.replace(" ", "%20")));
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

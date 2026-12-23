package ma.talenthub.charge;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Le strict nécessaire de l'API publique pour préparer un test : une entreprise et ses offres. */
final class Api {

    record Company(UUID id, String slug, String token) {
    }

    record Offer(UUID id, String slug) {
    }

    private static final List<String> TITLES = List.of("Développeur Java", "Développeuse React", "Data analyst",
            "Ingénieur DevOps", "Développeur mobile", "Comptable", "Chargé de recrutement", "Commercial B2B",
            "Chef de projet", "Contrôleur de gestion");

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();

    /** Crée l'entreprise, ou s'y reconnecte si un test précédent l'a déjà créée. */
    Company company(String name, String email) {
        Response created = send(null, "POST", "/auth/register", Map.of("companyName", name, "companyType",
                "EMPLOYER", "fullName", "Testeur de charge", "email", email, "password", Config.PASSWORD,
                "locale", "fr", "timezone", "Africa/Casablanca"));
        JsonNode session = created.status() == 409
                ? expect(send(null, "POST", "/auth/login", Map.of("email", email, "password", Config.PASSWORD)))
                : expect(created);
        JsonNode company = session.get("company");
        return new Company(UUID.fromString(company.get("id").asString()), company.get("slug").asString(),
                session.get("accessToken").asString());
    }

    /** Les offres publiées de l'entreprise, complétées jusqu'à {@code count}. */
    List<Offer> publishedOffers(Company company, int count) {
        List<Offer> offers = new ArrayList<>();
        for (JsonNode offer : expect(send(company.token(), "GET", "/offers?status=PUBLISHED&size=100", null))
                .get("items")) {
            offers.add(new Offer(UUID.fromString(offer.get("id").asString()), offer.get("slug").asString()));
        }
        while (offers.size() < count) {
            String title = TITLES.get(offers.size() % TITLES.size()) + " " + (offers.size() + 1);
            JsonNode offer = expect(send(company.token(), "POST", "/offers", Map.ofEntries(
                    Map.entry("title", title),
                    Map.entry("department", "Ingénierie"),
                    Map.entry("city", "Casablanca"),
                    Map.entry("workMode", "HYBRID"),
                    Map.entry("contractType", "CDI"),
                    Map.entry("minExperienceYears", 2),
                    Map.entry("educationLevel", "BAC3"),
                    Map.entry("summary", "Offre utilisée par les tests de charge."),
                    Map.entry("description", "## Vos missions\n- Concevoir, développer et maintenir nos services\n"
                            + "- Travailler en équipe, écrire des tests et relire le code\n"),
                    Map.entry("skills", List.of(skill("Java", 5, true), skill("Spring Boot", 4, false),
                            skill("SQL", 3, false), skill("Docker", 2, false))),
                    Map.entry("languages", List.of(Map.of("code", "fr", "level", "B2", "required", false))),
                    Map.entry("questions", List.of()),
                    Map.entry("language", "fr"))));
            UUID id = UUID.fromString(offer.get("id").asString());
            expect(send(company.token(), "POST", "/offers/" + id + "/publish", null));
            offers.add(new Offer(id, offer.get("slug").asString()));
        }
        return offers;
    }

    JsonNode get(String token, String path) {
        return expect(send(token, "GET", path, null));
    }

    private static Map<String, Object> skill(String name, int weight, boolean required) {
        return Map.of("name", name, "weight", weight, "required", required);
    }

    private record Response(int status, String body, String request) {
    }

    private Response send(String token, String method, String path, Object body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(Config.API + "/api/v1" + path))
                .header("X-Requested-With", "talenthub")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), response.body(), method + " " + path);
        } catch (IOException e) {
            throw new IllegalStateException("API injoignable sur " + Config.API, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private JsonNode expect(Response response) {
        if (response.status() >= 300) {
            throw new IllegalStateException(response.request() + " : " + response.status() + " " + response.body());
        }
        return response.body().isEmpty() ? null : json.readTree(response.body());
    }
}

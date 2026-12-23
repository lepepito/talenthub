package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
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

    /** Réservées à l'éditeur du service : un client doit recevoir 403. */
    private static final Set<String> PLATFORM_ONLY = Set.of("GET /api/v1/platform/companies");

    /** Appel d'une route avec le jeton de A : chemin visant B, corps éventuel, statut attendu. */
    private record Attack(String path, String body, int expectedStatus) {
    }

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    @Test
    void noRouteExposesAnotherCompanysData() throws Exception {
        Tenant a = registerCompany("Entreprise A");
        Tenant b = registerCompany("Entreprise B Secrete");
        String victimTemplate = createCustomTemplate(b, "Modèle Secrete");
        List<String> secrets = List.of(b.companyId().toString(), b.adminId().toString(), b.email(), "Secrete");

        Map<String, Attack> attacks = attacksAgainst(b, victimTemplate);
        Set<String> declared = new TreeSet<>(attacks.keySet());
        declared.addAll(ANONYMOUS);
        declared.addAll(PLATFORM_ONLY);
        assertThat(apiRoutes()).as("toute route de l'API doit avoir un scénario d'isolation")
                .isSubsetOf(declared);

        for (var entry : attacks.entrySet()) {
            String route = entry.getKey();
            Attack attack = entry.getValue();
            var builder = as(a, request(HttpMethod.valueOf(route.substring(0, route.indexOf(' '))), attack.path()));
            if (attack.body() != null) {
                builder.contentType(MediaType.APPLICATION_JSON).content(attack.body());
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
            var response = mvc.perform(as(a, request(HttpMethod.GET, route.substring(route.indexOf(' ') + 1))))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).as(route).isEqualTo(403);
        }

        // Les données de B sont intactes.
        var after = mvc.perform(as(b, request(HttpMethod.GET, "/api/v1/me"))).andReturn().getResponse();
        assertThat(read(after.getContentAsString()).path("user").path("active").asBoolean()).isTrue();
        assertThat(read(after.getContentAsString()).path("company").path("name").asString())
                .isEqualTo("Entreprise B Secrete");
    }

    private Map<String, Attack> attacksAgainst(Tenant victim, String victimTemplate) {
        Map<String, Attack> attacks = new LinkedHashMap<>();
        attacks.put("GET /api/v1/me", new Attack("/api/v1/me", null, 200));
        attacks.put("GET /api/v1/company", new Attack("/api/v1/company", null, 200));
        attacks.put("PUT /api/v1/company", new Attack("/api/v1/company", """
                {"name":"Entreprise A","defaultLocale":"fr","timezone":"Africa/Casablanca",
                 "brandColor":"#112233","retentionMonths":12}""", 200));
        attacks.put("GET /api/v1/users", new Attack("/api/v1/users", null, 200));
        attacks.put("POST /api/v1/users", new Attack("/api/v1/users", """
                {"email":"intrus@exemple.ma","fullName":"Intrus","role":"RECRUITER",
                 "password":"motdepasse-123"}""", 201));
        attacks.put("PATCH /api/v1/users/{id}",
                new Attack("/api/v1/users/" + victim.adminId(), "{\"active\":false}", 404));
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

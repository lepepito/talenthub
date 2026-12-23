package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.messaging.MessageStatus;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** De bout en bout : modèle réécrit, message mis en file, envoyé par le worker, reçu par SMTP. */
class MessagingIT extends IntegrationTest {

    @Autowired
    private Messaging messaging;

    @Autowired
    private TenantScope tenantScope;

    @Test
    void aTemplateRewrittenByTheCompanyIsSentByTheWorker() throws Exception {
        Tenant company = registerCompany("Atlas Tech");
        mvc.perform(as(company, put("/api/v1/message-templates/application-received/fr"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("name", "Accusé", "subject",
                                "Merci {{candidate.firstName}}", "body",
                                "Candidature à {{offer.title}} chez {{company.name}} : {{trackingUrl}}"))))
                .andExpect(status().isOk());

        var offer = publishedOffer(company, "Développeur <Java>");
        String to = "salma-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", to, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        String applicationId = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"),
                null, 200).path("applications").path(0).path("id").asString();

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(tenantScope
                .execute(company.companyId(), () -> messaging.history(UUID.fromString(applicationId))))
                .singleElement()
                .satisfies(m -> assertThat(m.status()).isEqualTo(MessageStatus.SENT)));

        String inbox = mailpit("/api/v1/search?query=" + to);
        var message = read(inbox).path("messages").path(0);
        assertThat(message.path("Subject").asString()).isEqualTo("Merci Salma");
        String full = mailpit("/api/v1/message/" + message.path("ID").asString());
        assertThat(read(full).path("Text").asString())
                .contains("Candidature à Développeur <Java> chez Atlas Tech : http://localhost:3001/suivi/");
        // La version HTML échappe les valeurs : pas d'injection de balises depuis un intitulé d'offre.
        assertThat(read(full).path("HTML").asString()).contains("Développeur &lt;Java&gt;")
                .contains("<a href=\"http://localhost:3001/suivi/");
    }

    @Test
    void aCustomTemplateCanBeTranslatedAndItsRemovalDoesNotBlockTheBoard() throws Exception {
        Tenant company = registerCompany("Modèles");
        String key = send(company, post("/api/v1/message-templates"), """
                {"locale":"ar","name":"دعوة","subject":"موعد","body":"مرحبا {{candidate.firstName}}"}""", 201)
                .path("key").asString();
        send(company, put("/api/v1/message-templates/" + key + "/en"), """
                {"name":"Invitation","subject":"Meeting","body":"Hello {{candidate.firstName}}"}""", 200);

        var offer = publishedOffer(company, "Comptable");
        String offerPath = "/api/v1/offers/" + offer.path("id").asString();
        String to = "nadia-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Nadia", to, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        var board = send(company, get(offerPath + "/applications"), null, 200);
        String applicationId = board.path("applications").path(0).path("id").asString();
        String first = board.path("stages").path(0).path("id").asString();
        String second = board.path("stages").path(1).path("id").asString();
        var stages = (ArrayNode) board.path("stages");
        ((ObjectNode) stages.path(1)).put("emailTemplate", key);
        send(company, put(offerPath + "/pipeline"), json.writeValueAsString(Map.of("stages", stages)), 200);

        // La candidature est en français, le modèle non : il part dans une langue qu'il a.
        String move = json.writeValueAsString(Map.of("ids", List.of(applicationId), "stageId", second));
        String back = json.writeValueAsString(Map.of("ids", List.of(applicationId), "stageId", first));
        send(company, post("/api/v1/applications/move"), move, 200);
        assertThat(subjects(company, applicationId)).contains("Meeting");

        send(company, delete("/api/v1/message-templates/" + key + "/en"), null, 204);
        send(company, delete("/api/v1/message-templates/" + key + "/ar"), null, 204);
        send(company, post("/api/v1/applications/move"), back, 200);
        send(company, post("/api/v1/applications/move"), move, 200);
        assertThat(subjects(company, applicationId)).filteredOn("Meeting"::equals).hasSize(1);
    }

    private List<String> subjects(Tenant company, String applicationId) {
        return tenantScope.execute(company.companyId(), () -> messaging.history(UUID.fromString(applicationId))
                .stream().map(MessageView::subject).toList());
    }

    @Test
    void unknownVariablesAreRefused() throws Exception {
        Tenant company = registerCompany("Variables");
        mvc.perform(as(company, post("/api/v1/message-templates"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"locale":"fr","name":"Test","subject":"Bonjour","body":"{{candidate.password}}"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("template.unknown_variable"));
    }

    private static String mailpit(String path) throws Exception {
        URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).body();
        }
    }
}

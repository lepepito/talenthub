package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.messaging.MessageStatus;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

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

        UUID applicationId = UUID.randomUUID();
        String to = "salma-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        tenantScope.run(company.companyId(), () -> messaging.sendTemplate(Messaging.APPLICATION_RECEIVED,
                new Messaging.Envelope(to, "Salma Bennani", "fr", applicationId, UUID.randomUUID(),
                        Map.of("candidate.firstName", "Salma", "offer.title", "Développeur <Java>",
                                "trackingUrl", "http://localhost:3001/suivi/abc"),
                        null)));

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(tenantScope
                .execute(company.companyId(), () -> messaging.history(applicationId)))
                .singleElement()
                .satisfies(m -> assertThat(m.status()).isEqualTo(MessageStatus.SENT)));

        String inbox = mailpit("/api/v1/search?query=" + to);
        var message = read(inbox).path("messages").path(0);
        assertThat(message.path("Subject").asString()).isEqualTo("Merci Salma");
        String full = mailpit("/api/v1/message/" + message.path("ID").asString());
        assertThat(read(full).path("Text").asString())
                .contains("Candidature à Développeur <Java> chez Atlas Tech : http://localhost:3001/suivi/abc");
        // La version HTML échappe les valeurs : pas d'injection de balises depuis un intitulé d'offre.
        assertThat(read(full).path("HTML").asString()).contains("Développeur &lt;Java&gt;")
                .contains("<a href=\"http://localhost:3001/suivi/abc\"");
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

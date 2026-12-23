package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.Docx;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** Espace candidat (connexion par lien, profil, CV repris) et échanges avec l'équipe. */
class PortalIT extends IntegrationTest {

    private static final String SESSION = "X-Candidate-Session";
    private static final byte[] CV = Docx.of(List.of("Salma BENNANI", "Développeuse Java",
            "Expériences professionnelles", "Développeuse Java, Atos - janvier 2021 - présent", "Formation",
            "Master informatique, 2018 - 2020", "Compétences", "Java, Spring Boot"), List.of());

    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;

    @Test
    void theCandidateSignsInWithAOneTimeLinkAndManagesTheProfile() throws Exception {
        Tenant company = registerCompany("Atlas Espace");
        Tenant other = registerCompany("Autre Espace");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String email = email("salma");
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), CV)
                .getStatus()).isEqualTo(202);
        String portal = portal(company);

        // Une adresse inconnue reçoit la même réponse, mais aucun e-mail.
        String unknown = email("inconnu");
        send(null, post(portal + "/links"), body(Map.of("email", unknown)), 202);
        send(null, post(portal + "/links"), body(Map.of("email", email.toUpperCase())), 202);
        String link = linkToken(email, "Votre lien de connexion", "/" + company.slug() + "/espace/connexion/");
        assertThat(subjects(unknown)).isEmpty();

        // Le lien n'a de valeur que chez l'entreprise qui l'a envoyé, et ne sert qu'une fois.
        send(null, post(portal(other) + "/sessions"), body(Map.of("token", link)), 404);
        JsonNode session = send(null, post(portal + "/sessions"), body(Map.of("token", link)), 201);
        String token = session.path("token").asString();
        assertThat(session.path("expiresAt").asString()).isNotBlank();
        assertThat(send(null, post(portal + "/sessions"), body(Map.of("token", link)), 404).path("code").asString())
                .isEqualTo("portal.link_expired");

        JsonNode me = send(null, signedIn(get(portal + "/me"), token), null, 200);
        assertThat(me.path("email").asString()).isEqualTo(email);
        assertThat(me.path("cv").path("filename").asString()).endsWith(".docx");
        assertThat(me.path("talentPool").asBoolean()).isFalse();
        assertThat(me.path("retentionMonths").asInt()).isPositive();

        // Sans session, avec une session inventée ou celle d'une autre entreprise : rien.
        assertThat(send(null, get(portal + "/me"), null, 401).path("code").asString())
                .isEqualTo("portal.session_expired");
        send(null, signedIn(get(portal + "/me"), "inventee"), null, 401);
        send(null, signedIn(get(portal(other) + "/me"), token), null, 401);
        send(null, signedIn(get(portal(other) + "/applications"), token), null, 401);

        send(null, signedIn(put(portal + "/me"), token), body(Map.of("firstName", "Salma", "lastName", "El Amrani",
                "phone", "0611223344", "city", "Rabat", "locale", "fr")), 204);
        JsonNode updated = send(null, signedIn(get(portal + "/me"), token), null, 200);
        assertThat(updated.path("lastName").asString()).isEqualTo("El Amrani");
        assertThat(updated.path("city").asString()).isEqualTo("Rabat");
        JsonNode card = board(company, offer).path("applications").path(0);
        assertThat(card.path("lastName").asString()).isEqualTo("El Amrani");

        JsonNode mine = send(null, signedIn(get(portal + "/applications"), token), null, 200);
        assertThat(mine).hasSize(1);
        assertThat(mine.path(0).path("offerTitle").asString()).isEqualTo("Développeur Java");
        send(null, get("/api/v1/public/tracking/" + mine.path(0).path("trackingToken").asString()), null, 200);
        var file = mvc.perform(signedIn(get(portal + "/me/cv"), token)).andReturn().getResponse();
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(file.getContentAsByteArray()).isEqualTo(CV);
        assertThat(file.getHeader("Content-Disposition")).startsWith("attachment");

        // Une fois déconnecté, le jeton ne vaut plus rien.
        send(null, signedIn(delete(portal + "/sessions/current"), token), null, 204);
        send(null, signedIn(get(portal + "/me"), token), null, 401);
    }

    @Test
    void theSignedInCandidateAppliesToAnotherOfferWithTheSavedCv() throws Exception {
        Tenant company = registerCompany("Reprise");
        JsonNode first = publishedOffer(company, "Développeur Java");
        JsonNode second = publishedOffer(company, "Ingénieur Java");
        String email = email("salma");
        assertThat(apply(company.slug(), first.path("slug").asString(), form(first, "Salma", email, "yes"), CV)
                .getStatus()).isEqualTo(202);
        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> assertThat(
                board(company, first).path("applications").path(0).path("score").isInt()).isTrue());
        String token = signIn(company, email);

        // Le CV du profil n'est repris que pour la personne connectée, avec sa propre adresse.
        Map<String, Object> form = form(second, "Salma", email, "yes");
        MockHttpServletResponse anonymous = applySignedIn(company, second, form, null);
        assertThat(anonymous.getStatus()).isEqualTo(400);
        assertThat(anonymous.getContentAsString()).contains("upload.missing");
        Map<String, Object> someoneElse = form(second, "Karim", email("karim"), "yes");
        assertThat(applySignedIn(company, second, someoneElse, token).getStatus()).isEqualTo(400);

        assertThat(applySignedIn(company, second, form, token).getStatus()).isEqualTo(202);

        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> {
            JsonNode card = board(company, second).path("applications").path(0);
            assertThat(card.path("score").isInt()).isTrue();
        });
        assertThat(board(company, second).path("applications")).hasSize(1);
        assertThat(send(null, signedIn(get(portal(company) + "/applications"), token), null, 200)).hasSize(2);
        long documents = tenantScope.execute(company.companyId(),
                () -> jdbc.sql("select count(*) from candidate_document").query(Long.class).single());
        assertThat(documents).isEqualTo(1);
    }

    @Test
    void theCandidateWritesToTheTeamAndTheExchangesFollowTheDataRights() throws Exception {
        Tenant company = registerCompany("Messages");
        JsonNode offer = publishedOffer(company, "Comptable");
        String email = email("salma");
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), CV)
                .getStatus()).isEqualTo(202);
        String application = board(company, offer).path("applications").path(0).path("id").asString();
        String tracking = linkToken(email, "Votre candidature au poste", "/suivi/");
        String thread = "/api/v1/public/tracking/" + tracking + "/messages";

        send(null, post(thread), body(Map.of("body", "   ")), 400);
        send(null, post(thread), body(Map.of("body", "Puis-je décaler l'entretien à jeudi ?")), 201);
        send(null, post(thread), body(Map.of("body", "Vendredi me convient aussi.")), 201);

        // Un seul e-mail à l'équipe tant que rien n'a été lu, et sans le contenu du message.
        JsonNode alert = message(company.email(), "Message de Salma Bennani");
        assertThat(alert.path("Text").asString()).contains("/offres/" + offer.path("id").asString())
                .doesNotContain("jeudi");
        assertThat(teamAlerts(company)).isEqualTo(1);

        assertThat(board(company, offer).path("applications").path(0).path("newMessage").asBoolean()).isTrue();
        JsonNode detail = send(company, get("/api/v1/applications/" + application), null, 200);
        assertThat(detail.path("messages").toString()).contains("jeudi", "INBOUND");
        assertThat(detail.path("events").toString()).contains("CANDIDATE_MESSAGE");
        // Le candidat voit ses messages et les e-mails reçus, jamais ceux destinés à l'équipe.
        JsonNode seen = send(null, get(thread), null, 200);
        assertThat(seen.toString()).contains("jeudi", "Votre candidature au poste")
                .doesNotContain("vous a écrit");

        send(company, post("/api/v1/applications/" + application + "/messages/read"), null, 204);
        send(company, post("/api/v1/applications/" + application + "/messages/read"), null, 204);
        assertThat(board(company, offer).path("applications").path(0).path("newMessage").asBoolean()).isFalse();
        send(null, post(thread), body(Map.of("body", "Merci !")), 201);
        assertThat(teamAlerts(company)).isEqualTo(2);

        // La copie contient ses messages et ses connexions ; la suppression ferme sa session.
        String token = signIn(company, email);
        send(null, signedIn(post(portal(company) + "/data-link"), token), "{\"request\":\"EXPORT\"}", 202);
        String export = linkToken(email, "Vos données chez", "/mes-donnees/");
        var file = mvc.perform(get("/api/v1/public/data/" + export + "/file")).andReturn().getResponse();
        JsonNode data = read(new String(unzipEntry(file.getContentAsByteArray(), "donnees.json"),
                StandardCharsets.UTF_8));
        assertThat(data.path("messages").path("envoyes").toString()).contains("jeudi", "Vendredi", "Merci !");
        assertThat(data.path("messages").path("recus").toString()).doesNotContain("vous a écrit");
        assertThat(data.path("espace_candidat")).isNotEmpty();

        send(null, post("/api/v1/public/tracking/" + tracking + "/data-link"), "{\"request\":\"ERASURE\"}", 202);
        String erasure = linkToken(email, "Confirmez la suppression", "/mes-donnees/");
        send(null, post("/api/v1/public/data/" + erasure + "/erasure"), null, 204);
        send(null, signedIn(get(portal(company) + "/me"), token), null, 401);
        long left = tenantScope.execute(company.companyId(), () -> jdbc
                .sql("select (select count(*) from candidate_message) + (select count(*) from candidate_access)")
                .query(Long.class).single());
        assertThat(left).isZero();
    }

    private String signIn(Tenant company, String email) throws Exception {
        send(null, post(portal(company) + "/links"), body(Map.of("email", email)), 202);
        String link = linkToken(email, "Votre lien de connexion", "/espace/connexion/");
        return send(null, post(portal(company) + "/sessions"), body(Map.of("token", link)), 201)
                .path("token").asString();
    }

    private long teamAlerts(Tenant company) {
        return tenantScope.execute(company.companyId(), () -> jdbc
                .sql("select count(*) from message where template_key = 'staff-candidate-message'")
                .query(Long.class).single());
    }

    private MockHttpServletResponse applySignedIn(Tenant company, JsonNode offer, Map<String, ?> application,
            String session) throws Exception {
        var request = multipart("/api/v1/public/companies/" + company.slug() + "/offers/"
                + offer.path("slug").asString() + "/applications")
                .file(new MockMultipartFile("application", "", MediaType.APPLICATION_JSON_VALUE,
                        json.writeValueAsBytes(application)));
        if (session != null) {
            request.header(SESSION, session);
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    private JsonNode board(Tenant company, JsonNode offer) throws Exception {
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200);
    }

    private static MockHttpServletRequestBuilder signedIn(MockHttpServletRequestBuilder request, String session) {
        return request.header(SESSION, session);
    }

    private String body(Map<String, ?> values) {
        return json.writeValueAsString(values);
    }

    private static String portal(Tenant company) {
        return "/api/v1/public/companies/" + company.slug() + "/portal";
    }

    private static String email(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
    }

    private static byte[] unzipEntry(byte[] zip, String name) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (entry.getName().equals(name)) {
                    return in.readAllBytes();
                }
            }
        }
        throw new AssertionError("Absent de l'archive : " + name);
    }
}

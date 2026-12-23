package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.w3c.dom.Document;
import tools.jackson.databind.JsonNode;

/** Diffusion (A4) : flux d'offres et candidatures envoyées par les partenaires. */
class IntegrationsIT extends IntegrationTest {

    @Test
    void feedsListOpenOffersWithoutSelectionCriteriaAndCarryTheSource() throws Exception {
        Tenant company = registerCompany("Flux SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java & Spring");
        // Un brouillon ne sort pas ; un caractère de contrôle collé ne casse pas le XML.
        send(company, post("/api/v1/offers"), """
                {"title":"Brouillon caché","language":"fr","workMode":"REMOTE","contractType":"CDD"}""", 201);
        String bell = publishedOffer(company, "Comptable\u0007 senior").path("slug").asString();

        String base = "/api/v1/public/companies/" + company.slug();
        JsonNode json = send(null, get(base + "/feed.json?source=rekrute"), null, 200);
        assertThat(json.path("offers")).hasSize(2);
        JsonNode first = json.path("offers").values().stream()
                .filter(o -> o.path("details").path("slug").asString().equals(offer.path("slug").asString()))
                .findFirst().orElseThrow();
        assertThat(first.path("url").asString())
                .endsWith("/" + company.slug() + "/offres/" + offer.path("slug").asString() + "?source=rekrute");
        assertThat(first.path("reference").asString()).isEqualTo(offer.path("id").asString());
        assertThat(json.toString()).doesNotContain("eliminatory", "acceptedAnswers", "weight", "Brouillon");

        MockHttpServletResponse xml = mvc.perform(get(base + "/feed.xml?source=anapec")).andReturn().getResponse();
        assertThat(xml.getStatus()).isEqualTo(200);
        assertThat(xml.getContentType()).startsWith("application/xml");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        Document document = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(xml.getContentAsByteArray()));
        assertThat(document.getElementsByTagName("job").getLength()).isEqualTo(2);
        assertThat(xml.getContentAsString(StandardCharsets.UTF_8))
                .contains("Développeur Java &amp; Spring", "Comptable senior", bell, "?source=anapec");

        assertThat(send(null, get(base + "/feed.json?source=<script>"), null, 400).path("code").asString())
                .isEqualTo("feed.source");
    }

    @Test
    void aPartnerSendsApplicationsWithItsKeyUntilItIsRevoked() throws Exception {
        Tenant company = registerCompany("Partenaires SARL");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        JsonNode created = send(company, post("/api/v1/api-keys"),
                "{\"name\":\"Rekrute\",\"channel\":\"JOB_BOARD\"}", 201);
        String secret = created.path("secret").asString();
        assertThat(secret).startsWith("th_");
        JsonNode listed = send(company, get("/api/v1/api-keys"), null, 200);
        assertThat(listed.toString()).doesNotContain(secret);
        assertThat(listed.path(0).path("hint").asString()).isEqualTo(secret.substring(secret.length() - 4));

        JsonNode me = send(null, get("/api/v1/integrations/me").header("Authorization", "Bearer " + secret), null, 200);
        assertThat(me.path("company").asString()).isEqualTo(company.slug());

        var form = form(offer, "Salma", "salma-partner@exemple.ma", "yes");
        form.put("source", "ce champ est ignoré");
        assertThat(partnerApply(secret, offer.path("slug").asString(), form).getStatus()).isEqualTo(202);
        JsonNode card = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0);
        assertThat(card.path("source").asString()).isEqualTo("JOB_BOARD");
        JsonNode detail = send(company, get("/api/v1/applications/" + card.path("id").asString()), null, 200);
        assertThat(detail.path("sourceDetail").asString()).isEqualTo("Rekrute");
        assertThat(message("salma-partner@exemple.ma", "Votre candidature").path("Text").asString())
                .contains("/suivi/");

        // Sans réponses (le partenaire n'a pas posé les questions) : reçue, à vérifier. Le site carrière
        // les exige toujours.
        var bare = form(offer, "Imane", "imane-partner@exemple.ma", "yes");
        bare.remove("answers");
        bare.put("talentPool", true);
        assertThat(apply(company.slug(), offer.path("slug").asString(), bare, PDF).getStatus()).isEqualTo(400);
        assertThat(partnerApply(secret, offer.path("slug").asString(), bare).getStatus()).isEqualTo(202);
        JsonNode applications = send(company,
                get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200).path("applications");
        List<JsonNode> flagged = applications.valueStream()
                .filter(a -> a.path("knockoutStatus").asString().equals("TO_REVIEW"))
                .toList();
        assertThat(flagged).hasSize(1);
        // L'accord pour le vivier ne passe pas par le partenaire.
        assertThat(send(company, get("/api/v1/applications/" + flagged.getFirst().path("id").asString()), null, 200)
                .path("consents").toString()).doesNotContain("TALENT_POOL");

        // La clé d'une entreprise ne vise que ses offres.
        Tenant other = registerCompany("Autre SARL");
        String theirs = publishedOffer(other, "Poste ailleurs").path("slug").asString();
        assertThat(partnerApply(secret, theirs, form).getStatus()).isEqualTo(404);

        // Une clé inventée, mal formée ou un jeton d'utilisateur sont refusés.
        String forged = secret.substring(0, secret.length() - 4) + "AAAA";
        for (String header : new String[] {"Bearer " + forged, "Bearer th_abc", "Bearer " + company.token(), ""}) {
            assertThat(mvc.perform(get("/api/v1/integrations/me").header("Authorization", header))
                    .andReturn().getResponse().getStatus()).as(header).isEqualTo(401);
        }

        send(company, delete("/api/v1/api-keys/" + created.path("key").path("id").asString()), null, 204);
        assertThat(partnerApply(secret, offer.path("slug").asString(),
                form(offer, "Youssef", "youssef-partner@exemple.ma", "yes")).getStatus()).isEqualTo(401);
    }

    private MockHttpServletResponse partnerApply(String secret, String offer, Map<String, ?> application)
            throws Exception {
        return mvc.perform(multipart("/api/v1/integrations/offers/" + offer + "/applications")
                        .file(new MockMultipartFile("application", "", MediaType.APPLICATION_JSON_VALUE,
                                json.writeValueAsBytes(application)))
                        .file(new MockMultipartFile("cv", "cv.pdf", "application/pdf", PDF))
                        .header("Authorization", "Bearer " + secret))
                .andReturn().getResponse();
    }
}

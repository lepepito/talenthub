package ma.talenthub.candidates.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/** Fichiers : contrôlés par l'antivirus à l'envoi, téléchargés par des liens signés à durée limitée (§8). */
class FileSecurityIT extends IntegrationTest {

    @Autowired
    private FileTokens tokens;

    @Test
    void anInfectedFileIsRefusedAtUpload() throws Exception {
        Tenant company = registerCompany("Antivirus");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        // Fichier de test standard des antivirus, en deux morceaux pour que celui du poste ne bloque pas la source.
        String eicar = "X5O!P%@AP[4\\PZX54(P^)7CC)7}$" + "EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*";
        byte[] cv = (new String(PDF, StandardCharsets.US_ASCII) + eicar).getBytes(StandardCharsets.US_ASCII);

        var response = apply(company.slug(), offer.path("slug").asString(),
                form(offer, "Salma", "salma-virus@exemple.ma", "yes"), cv);

        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("upload.infected");
    }

    @Test
    void aDownloadLinkIsSignedAndExpires() throws Exception {
        Tenant company = registerCompany("Liens");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        assertThat(apply(company.slug(), offer.path("slug").asString(),
                form(offer, "Salma", "salma-lien@exemple.ma", "yes"), PDF).getStatus()).isEqualTo(202);
        String application = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"),
                null, 200).path("applications").path(0).path("id").asString();
        String document = send(company, get("/api/v1/applications/" + application), null, 200)
                .path("documents").path(0).path("id").asString();

        String link = send(company, get("/api/v1/applications/" + application + "/documents/" + document + "/link"),
                null, 200).path("url").asString();
        assertThat(mvc.perform(get(link)).andReturn().getResponse().getContentAsByteArray()).isEqualTo(PDF);

        String expired = TenantContext.call(company.companyId(),
                () -> tokens.create(UUID.fromString(document), Instant.now().minusSeconds(1)));
        send(null, get("/api/v1/public/files/" + expired), null, 404);
        // Un seul caractère changé dans le contenu, et la signature ne correspond plus.
        String token = link.substring(link.lastIndexOf('/') + 1);
        String forged = (token.startsWith("A") ? "B" : "A") + token.substring(1);
        send(null, get("/api/v1/public/files/" + forged), null, 404);
    }
}

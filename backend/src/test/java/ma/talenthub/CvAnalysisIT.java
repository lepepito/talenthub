package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import ma.talenthub.support.IntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Un CV déposé est lu par le worker ; le recruteur peut corriger ce qui a été compris. */
class CvAnalysisIT extends IntegrationTest {

    @Test
    void anApplicationCvIsAnalysedThenCorrected() throws Exception {
        Tenant company = registerCompany("Analyse");
        String analysis = "/api/v1/applications/" + applyWith(company, cv()) + "/cv-analysis";

        JsonNode done = awaitStatus(company, analysis, "DONE");

        assertThat(done.path("method").asString()).isEqualTo("TEXT");
        JsonNode profile = done.path("profile");
        assertThat(profile.path("lastName").asString()).isEqualTo("Bennani");
        assertThat(profile.path("educationLevel").asString()).isEqualTo("BAC5");
        assertThat(profile.path("experienceMonths").asInt()).isGreaterThan(36);
        assertThat(profile.path("skills").findValuesAsString("id")).contains("java", "spring-boot");
        assertThat(done.path("text").asString()).contains("Spring Boot");

        JsonNode corrected = send(company, put(analysis), """
                {"experienceMonths":48,"skills":["Java","Kubernetes","Gestion de stock"],
                 "languages":[{"code":"fr","level":"C2"}]}""", 200);

        assertThat(corrected.path("edited").asBoolean()).isTrue();
        assertThat(corrected.path("profile").path("experienceMonths").asInt()).isEqualTo(48);
        assertThat(corrected.path("profile").path("skills").findValuesAsString("id"))
                .containsExactly("java", "kubernetes", "custom:gestion de stock");
        // Une compétence déjà trouvée dans le texte garde sa position, pour le surlignage.
        assertThat(corrected.path("profile").path("skills").path(0).path("start").asInt()).isNotNegative();

        send(company, post(analysis + "/retry"), null, 202);
        JsonNode again = awaitStatus(company, analysis, "DONE");
        assertThat(again.path("edited").asBoolean()).isFalse();
    }

    @Test
    void anUnreadableFileIsLeftForManualEntry() throws Exception {
        Tenant company = registerCompany("Illisible");
        String analysis = "/api/v1/applications/" + applyWith(company, PDF) + "/cv-analysis";

        JsonNode failed = awaitStatus(company, analysis, "FAILED");
        assertThat(failed.path("error").asString()).isNotBlank();

        JsonNode typed = send(company, put(analysis), """
                {"skills":["Java"],"educationLevel":"BAC3"}""", 200);
        assertThat(typed.path("status").asString()).isEqualTo("DONE");
        assertThat(typed.path("method").asString()).isEqualTo("MANUAL");
    }

    private String applyWith(Tenant company, byte[] file) throws Exception {
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String email = "nadia-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Nadia", email, "yes"), file)
                .getStatus()).isEqualTo(202);
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0).path("id").asString();
    }

    private JsonNode awaitStatus(Tenant company, String path, String status) throws Exception {
        await().atMost(Duration.ofSeconds(40)).untilAsserted(
                () -> assertThat(send(company, get(path), null, 200).path("status").asString()).isEqualTo(status));
        return send(company, get(path), null, 200);
    }

    private static byte[] cv() throws IOException {
        List<String> lines = List.of("Nadia BENNANI", "Développeuse Java", "Expériences professionnelles",
                "Développeuse Java, Atos - janvier 2021 - présent", "Formation", "Master informatique, 2018 - 2020",
                "Compétences", "Java, Spring Boot, PostgreSQL", "Langues", "Français courant, anglais B2");
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 740);
                for (String line : lines) {
                    content.showText(line);
                    content.newLineAtOffset(0, -18);
                }
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}

package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Thème et langues du site carrière de chaque entreprise (A3). */
class CareerSiteIT extends IntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0};

    @Test
    void theCompanyChoosesItsThemeDomainLanguagesTextAndLogo() throws Exception {
        Tenant company = registerCompany("Vitrine");
        String domain = "emploi." + company.slug() + ".ma";
        String settings = """
                {"name":"Vitrine","defaultLocale":"fr","timezone":"Africa/Casablanca","brandColor":"#7A1F5C",
                 "careerDomain":"%s","careerIntro":"Bienvenue","retentionMonths":24,"careerLocales":["fr","ar"],
                 "careerTranslations":{"ar":"مرحبا","en":""}}""".formatted(domain);
        send(company, put("/api/v1/company"), settings, 200);
        send(company, put("/api/v1/company"), settings.replace("[\"fr\",\"ar\"]", "[\"ar\"]"), 400);

        String site = "/api/v1/public/companies/" + company.slug();
        JsonNode french = send(null, get(site), null, 200);
        assertThat(french.path("intro").asString()).isEqualTo("Bienvenue");
        assertThat(french.path("brandColor").asString()).isEqualTo("#7A1F5C");
        // Le domaine propre mène à la même entreprise ; le proxy n'obtient un certificat que pour lui.
        String byDomain = "/api/v1/public/companies/by-domain?domain=";
        assertThat(send(null, get(byDomain + domain), null, 200).path("slug").asString()).isEqualTo(company.slug());
        send(null, get(byDomain + "inconnu." + domain), null, 404);
        assertThat(french.path("locales").toString()).isEqualTo("[\"fr\",\"ar\"]");
        assertThat(french.path("logoUrl").isNull()).isTrue();
        assertThat(send(null, get(site + "?lang=ar"), null, 200).path("intro").asString()).isEqualTo("مرحبا");
        send(null, get(site + "/logo"), null, 404);

        var svg = new MockMultipartFile("logo", "logo.svg", "image/svg+xml", "<svg/>".getBytes());
        assertThat(mvc.perform(as(company, multipart(HttpMethod.PUT, "/api/v1/company/logo").file(svg)))
                .andReturn().getResponse().getStatus()).isEqualTo(400);
        var png = new MockMultipartFile("logo", "logo.png", "image/png", PNG);
        assertThat(mvc.perform(as(company, multipart(HttpMethod.PUT, "/api/v1/company/logo").file(png)))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        String logoUrl = send(null, get(site), null, 200).path("logoUrl").asString();
        var image = mvc.perform(get(logoUrl.substring(0, logoUrl.indexOf('?')))).andReturn().getResponse();
        assertThat(image.getContentAsByteArray()).isEqualTo(PNG);
        assertThat(image.getContentType()).isEqualTo("image/png");

        send(company, delete("/api/v1/company/logo"), null, 200);
        send(null, get(site + "/logo"), null, 404);
    }
}

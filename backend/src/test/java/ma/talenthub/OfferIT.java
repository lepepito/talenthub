package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

class OfferIT extends IntegrationTest {

    @Test
    void anOfferGoesFromDraftToPublishedToClosedAndCanBeDuplicated() throws Exception {
        Tenant company = registerCompany("Offres Atlas");
        JsonNode draft = create(company, Map.of("title", "Développeur Java", "language", "fr", "workMode", "HYBRID",
                "contractType", "CDI", "skills", List.of(Map.of("name", "Java", "weight", 5, "required", true),
                        Map.of("name", "  java ", "weight", 1, "required", false))));
        assertThat(draft.path("status").asString()).isEqualTo("DRAFT");
        assertThat(draft.path("slug").asString()).isEqualTo("developpeur-java");
        assertThat(draft.path("skills").size()).as("compétences en double fusionnées").isEqualTo(1);
        String id = draft.path("id").asString();

        mvc.perform(as(company, post("/api/v1/offers/{id}/publish", id)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("offer.description_required"));

        mvc.perform(as(company, put("/api/v1/offers/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("title", "Développeur Java", "language", "fr",
                                "workMode", "HYBRID", "contractType", "CDI", "city", "Safi", "description",
                                "Construire notre plateforme", "translations", Map.of("en",
                                        Map.of("title", "Java developer", "description", "Build our platform")),
                                "version", draft.path("version").asLong()))))
                .andExpect(status().isOk());
        mvc.perform(as(company, post("/api/v1/offers/{id}/publish", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(get("/api/v1/public/companies/{slug}/offers", company.slug()).param("lang", "en"))
                .andExpect(jsonPath("$[0].title").value("Java developer"));
        mvc.perform(get("/api/v1/public/companies/{slug}", company.slug()))
                .andExpect(jsonPath("$.locales[1]").value("en"));

        mvc.perform(as(company, post("/api/v1/offers/{id}/close", id))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/public/companies/{slug}/offers/developpeur-java", company.slug()))
                .andExpect(status().isNotFound());

        mvc.perform(as(company, post("/api/v1/offers/{id}/duplicate", id)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Développeur Java (copie)"));
    }

    @Test
    void aClosedOfferCanBeRepublishedUntilItIsArchived() throws Exception {
        Tenant company = registerCompany("Offres Reprise");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String id = offer.path("id").asString();
        String page = "/api/v1/public/companies/" + company.slug() + "/offers/" + offer.path("slug").asString();

        mvc.perform(as(company, post("/api/v1/offers/{id}/close", id))).andExpect(status().isOk());
        mvc.perform(get(page)).andExpect(status().isNotFound());
        mvc.perform(as(company, post("/api/v1/offers/{id}/publish", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        mvc.perform(get(page)).andExpect(status().isOk());

        mvc.perform(as(company, post("/api/v1/offers/{id}/close", id))).andExpect(status().isOk());
        mvc.perform(as(company, post("/api/v1/offers/{id}/archive", id))).andExpect(status().isOk());
        mvc.perform(as(company, post("/api/v1/offers/{id}/publish", id))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("offer.archived"));
    }

    @Test
    void anOutdatedVersionIsRefused() throws Exception {
        Tenant company = registerCompany("Offres Versions");
        Map<String, Object> content = Map.of("title", "Poste", "language", "fr", "workMode", "REMOTE",
                "contractType", "CDD", "version", 0);
        String id = create(company, content).path("id").asString();
        mvc.perform(as(company, put("/api/v1/offers/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(content))).andExpect(status().isOk());

        mvc.perform(as(company, put("/api/v1/offers/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(content)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("data.stale"));
    }

    @Test
    void anOfferPastItsClosingDateCannotBePublished() throws Exception {
        Tenant company = registerCompany("Offres Dates");
        String id = create(company, Map.of("title", "Stage", "language", "fr", "workMode", "REMOTE",
                "contractType", "INTERNSHIP", "description", "PFE",
                "closesOn", LocalDate.now().minusDays(2).toString())).path("id").asString();

        mvc.perform(as(company, post("/api/v1/offers/{id}/publish", id)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("offer.closing_date_past"));
    }

    private JsonNode create(Tenant company, Map<String, Object> content) throws Exception {
        String response = mvc.perform(as(company, post("/api/v1/offers")).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(content)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return read(response);
    }
}

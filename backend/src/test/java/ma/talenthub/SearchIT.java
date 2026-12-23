package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.support.Docx;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

/** CVthèque (C5) : texte, facettes, fraîcheur de l'index et étanchéité entre entreprises. */
class SearchIT extends IntegrationTest {

    @Test
    void candidatesAreFoundByTextAndNarrowedDownByFacets() throws Exception {
        Tenant company = registerCompany("Recherche");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        applyWithCv(company, offer, "Nadia", null, "Développeuse Java", "Safi", "janvier 2019 - présent",
                "Java, Spring Boot, PostgreSQL", "Français courant, anglais B2");
        applyWithCv(company, offer, "Youssef", "Passionné par les systèmes embarqués.", "Ingénieur logiciel",
                "Casablanca", "septembre 2025 - présent", "C++, C#, Linux", "Arabe maternel");
        applyWithCv(company, offer, "Hind", null, "Data analyst", "Rabat", "mars 2022 - présent",
                "Python, SQL", "Français courant");
        awaitTotal(company, "", 3);

        // Le texte : racines des mots, noms techniques, extraits surlignés, lettre et nom incomplet.
        assertThat(names(search(company, "q=développeuses"))).contains("Nadia");
        // Les familles de métiers : un recruteur tape le métier ou l'activité, avec ou sans accents.
        assertThat(names(search(company, "q=developpement"))).containsExactly("Nadia");
        assertThat(names(search(company, "q=ingénierie"))).containsExactly("Youssef");
        JsonNode spring = search(company, "q={q}", "spring boot");
        assertThat(names(spring)).containsExactly("Nadia");
        assertThat(spring.path("results").path(0).path("matchedSkills").toString()).contains("Spring Boot");
        assertThat(spring.path("results").path(0).path("excerpts").path(0).asString()).contains("\u0002Spring");
        assertThat(names(search(company, "q={q}", "C++"))).containsExactly("Youssef");
        assertThat(names(search(company, "q={q}", "c#"))).containsExactly("Youssef");
        assertThat(names(search(company, "q=embarqué"))).containsExactly("Youssef");
        assertThat(names(search(company, "q=Hin"))).containsExactly("Hind");
        // Le titre de l'offre ne compte pas : seuls ceux qui connaissent Java répondent à « java ».
        assertThat(names(search(company, "q=java"))).containsExactly("Nadia");
        assertThat(names(search(company, "q={q}", "java -spring"))).isEmpty();

        // Les facettes comptent tout, et une sélection de ville laisse voir les autres villes.
        JsonNode all = search(company, "");
        assertThat(counts(all, "cities")).containsOnly(Map.entry("Safi", 1), Map.entry("Casablanca", 1),
                Map.entry("Rabat", 1));
        assertThat(counts(all, "experience")).containsEntry("JUNIOR", 1).containsEntry("CONFIRMED", 1)
                .containsEntry("SENIOR", 1);
        JsonNode cities = search(company, "city=Safi&city=Casablanca");
        assertThat(cities.path("total").asInt()).isEqualTo(2);
        assertThat(counts(cities, "cities")).containsKey("Rabat");
        assertThat(counts(cities, "skills")).containsKey("Java").doesNotContainKey("Python");
        // Deux facettes cochées : chacune compte sans sa propre sélection, mais avec celle de l'autre.
        JsonNode both = search(company, "city=Safi&city=Casablanca&experience=SENIOR");
        assertThat(names(both)).containsExactly("Nadia");
        assertThat(counts(both, "cities")).containsOnly(Map.entry("Safi", 1));
        assertThat(counts(both, "experience")).containsOnly(Map.entry("JUNIOR", 1), Map.entry("SENIOR", 1));
        assertThat(counts(both, "languages")).containsKey("fr").doesNotContainKey("ar");
        assertThat(both.path("facets").propertyNames()).containsExactly("skills", "cities", "availability",
                "experience", "education", "languages", "tags", "pools");
        // Les compétences se cumulent.
        assertThat(names(search(company, "skill=Java&skill=PostgreSQL"))).containsExactly("Nadia");
        assertThat(search(company, "skill=Java&skill=Python").path("total").asInt()).isZero();
        assertThat(names(search(company, "experience=JUNIOR"))).containsExactly("Youssef");
        assertThat(names(search(company, "language=ar"))).containsExactly("Youssef");
        assertThat(search(company, "size=2&page=1").path("results")).hasSize(1);
    }

    @Test
    void theIndexIsPrivateToTheCompanyAndForgetsErasedCandidates() throws Exception {
        Tenant company = registerCompany("Index privé");
        Tenant other = registerCompany("Voisin curieux");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        applyWithCv(company, offer, "Salma", null, "Développeuse Java", "Safi", "janvier 2020 - présent",
                "Java", "Français courant");
        awaitTotal(company, "q=salma", 1);

        assertThat(search(other, "q=salma").path("total").asInt()).isZero();
        assertThat(search(other, "").path("facets").path("skills")).isEmpty();

        send(company, post("/api/v1/search/reindex"), null, 202);
        awaitTotal(company, "q=salma", 1);

        String candidate = search(company, "q=salma").path("results").path(0).path("candidateId").asString();
        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        // La réponse ignore tout de suite la personne effacée ; l'index la retire ensuite.
        assertThat(search(company, "q=salma").path("results")).isEmpty();
        awaitTotal(company, "q=salma", 0);
    }

    private void applyWithCv(Tenant company, JsonNode offer, String firstName, String coverLetter, String headline,
            String city, String period, String skills, String languages) throws Exception {
        String email = firstName.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        Map<String, Object> form = form(offer, firstName, email, "yes");
        if (coverLetter != null) {
            form.put("coverLetter", coverLetter);
        }
        byte[] cv = Docx.of(List.of(firstName + " BENNANI", headline, city, "Expériences professionnelles",
                headline + ", Entreprise, " + period, "Formation", "Master informatique, 2017 - 2019",
                "Compétences", skills, "Langues", languages), List.of());
        var request = multipart("/api/v1/public/companies/" + company.slug() + "/offers/"
                + offer.path("slug").asString() + "/applications")
                .file(new MockMultipartFile("application", "", "application/json", json.writeValueAsBytes(form)))
                .file(new MockMultipartFile("cv", "cv.docx",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document", cv));
        assertThat(mvc.perform(request).andReturn().getResponse().getStatus()).isEqualTo(202);
    }

    private JsonNode search(Tenant company, String query, Object... values) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/search/candidates?" + query, values);
        return send(company, request, null, 200);
    }

    /** L'indexation passe par la file de tâches : on attend le nombre de fiches attendu. */
    private void awaitTotal(Tenant company, String query, int total) {
        await().atMost(Duration.ofSeconds(40)).untilAsserted(() -> {
            JsonNode found = search(company, query);
            assertThat(found.path("total").asInt()).isEqualTo(total);
            // Les compétences arrivent avec la lecture du CV, après la candidature.
            found.path("results").forEach(r -> assertThat(r.path("skills")).isNotEmpty());
        });
    }

    private static List<String> names(JsonNode found) {
        return found.path("results").valueStream().map(r -> r.path("firstName").asString()).toList();
    }

    private static Map<String, Integer> counts(JsonNode found, String facet) {
        return found.path("facets").path(facet).valueStream().collect(java.util.stream.Collectors
                .toMap(v -> v.path("value").asString(), v -> v.path("count").asInt()));
    }
}

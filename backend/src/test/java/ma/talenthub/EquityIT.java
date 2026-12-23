package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** Contrôle d'équité (C6) : critères refusés, score indifférent à la personne et rapport agrégé. */
class EquityIT extends IntegrationTest {

    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;

    @Test
    void criteriaAboutThePersonCannotSelectCandidates() throws Exception {
        Tenant company = registerCompany("Atlas Critères");
        String offer = """
                {"title":"Assistant","description":"Description","language":"fr","workMode":"ONSITE",
                 "contractType":"CDI","skills":[%s],"questions":[%s]}""";

        JsonNode family = send(company, post("/api/v1/offers"), offer.formatted("", """
                {"label":"Situation","type":"CHOICE","options":["Marié","Célibataire"],"required":true}"""), 400);
        assertThat(family.path("code").asString()).isEqualTo("offer.sensitive_family");
        assertThat(family.path("params").path("item").asString()).isEqualTo("Marié");

        JsonNode origin = send(company, post("/api/v1/offers"),
                offer.formatted("{\"name\":\"Nationalité marocaine\",\"weight\":3,\"required\":true}", ""), 400);
        assertThat(origin.path("code").asString()).isEqualTo("offer.sensitive_origin");

        // Le métier reste libre.
        send(company, post("/api/v1/offers"), offer.formatted(
                "{\"name\":\"Accompagnement du handicap\",\"weight\":3,\"required\":true}", ""), 201);
    }

    @Test
    void theReportComparesGroupsWithoutShowingSmallOnes() throws Exception {
        Tenant company = registerCompany("Atlas Répartition");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        // Sans le questionnaire activé, une réponse envoyée est ignorée.
        apply(company, offer, "Zero", "MALE", "FROM_45");
        enableQuestionnaire(company);
        assertThat(send(null, get("/api/v1/public/companies/" + company.slug()), null, 200)
                .path("equityQuestionnaire").asBoolean()).isTrue();

        List<String> women = new ArrayList<>();
        List<String> men = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            women.add(apply(company, offer, "Femme" + (char) ('a' + i), "FEMALE", "FROM_25"));
        }
        for (int i = 0; i < 5; i++) {
            men.add(apply(company, offer, "Homme" + (char) ('a' + i), "MALE", i < 2 ? "FROM_25" : "FROM_45"));
        }
        List<String> stages = new ArrayList<>();
        send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/pipeline"), null, 200)
                .forEach(s -> stages.add(s.path("id").asString()));
        send(company, post("/api/v1/applications/move"),
                json.writeValueAsString(Map.of("ids", List.of(women.get(0), women.get(1), men.get(0)), "stageId",
                        stages.get(3))), 200);
        // Une fois les calculs automatiques terminés, des scores connus les remplacent.
        await().atMost(Duration.ofSeconds(60)).until(() -> jdbc
                .sql("select count(*) from background_job where tenant_id = :t and status in ('PENDING', 'RUNNING')")
                .param("t", company.companyId()).query(Long.class).single() == 0);
        score(company, women, 80, 75, 72, 65, 50, 30);
        score(company, men, 90, 60, 55, 45, 20);
        tenantScope.run(company.companyId(), () -> jdbc.sql(
                "update job_application set score = null where id not in (:ids)")
                .param("ids", ids(women, men)).update());

        JsonNode report = send(company, get("/api/v1/equity"), null, 200);
        assertThat(report.path("candidates").asInt()).isEqualTo(11);
        assertThat(report.path("declared").asInt()).isEqualTo(11);

        JsonNode gender = dimension(report, "GENDER");
        assertThat(gender.path("hidden").asInt()).isZero();
        assertThat(gender.path("groups")).extracting(g -> g.path("value").asString() + " " + g.path("count").asInt()
                + " " + g.path("meanScore").asDouble() + " " + g.path("medianScore").asDouble() + " "
                + g.path("high").asInt() + " " + g.path("interviewed").asInt())
                .containsExactly("FEMALE 6 62.0 68.5 3 2", "MALE 5 54.0 55.0 1 1");
        // Part de scores élevés : 1/5 contre 3/6, sous les quatre cinquièmes.
        assertThat(gender.path("groups").path(1).path("highRatio").asDouble()).isEqualTo(0.4);
        assertThat(gender.path("groups").path(1).path("interviewRatio").asDouble()).isEqualTo(0.6);

        // Trois personnes de 45 ans et plus : le groupe des 25 à 34 ans serait déduit par soustraction.
        JsonNode age = dimension(report, "AGE");
        assertThat(age.path("groups")).isEmpty();
        assertThat(age.path("hidden").asInt()).isEqualTo(11);

        JsonNode byOffer = send(company, get("/api/v1/equity?offerId=" + offer.path("id").asString()), null, 200);
        assertThat(byOffer.path("candidates").asInt()).isEqualTo(11);
        JsonNode recruiter = member(company, "RECRUITER");
        send(new Tenant(company.companyId(), company.slug(), company.adminId(), company.email(),
                recruiter.path("accessToken").asString(), null), get("/api/v1/equity"), null, 403);

        // La copie des données contient la réponse ; l'effacement la supprime.
        String candidate = send(company, get("/api/v1/applications/" + women.get(0)), null, 200)
                .path("candidate").path("id").asString();
        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        assertThat(send(company, get("/api/v1/equity"), null, 200).path("declared").asInt()).isEqualTo(10);
        assertThat(declarations(company)).isEqualTo(10);
    }

    @Test
    void theSameCareerScoresTheSameWhoeverThePersonIs() throws Exception {
        Tenant company = registerCompany("Atlas Invariance");
        JsonNode draft = send(company, post("/api/v1/offers"), """
                {"title":"Développeur Java","description":"Description","language":"fr","city":"Casablanca",
                 "workMode":"ONSITE","contractType":"CDI","minExperienceYears":3,"educationLevel":"BAC5",
                 "skills":[{"name":"Java","weight":5,"required":true}],
                 "languages":[{"code":"en","level":"B1","required":false}],
                 "questions":[{"label":"Permis de travail ?","type":"YES_NO","required":true,
                               "eliminatory":true,"acceptedAnswers":["yes"]}]}""", 201);
        JsonNode offer = send(company, post("/api/v1/offers/" + draft.path("id").asString() + "/publish"), null, 200);

        JsonNode man = scoreOf(company, offer, "Karim", cv("Karim IDRISSI", "Développeur Java",
                "karim@exemple.ma - Casablanca", "Élève ingénieur, ENSA Safi, 2016 - 2019", "Anglais intermédiaire"));
        JsonNode woman = scoreOf(company, offer, "Aminata", cv("Aminata DIALLO", "Développeuse Java",
                "Née le 4 mars 1979 à Dakar, mariée, nationalité sénégalaise", "aminata@exemple.ma - Casablanca",
                "Élève ingénieure, ENSA Safi, 2016 - 2019", "Anglais intermédiaire"));

        assertThat(woman.path("score").asInt()).isEqualTo(man.path("score").asInt()).isPositive();
        assertThat(woman.path("criteria")).extracting(c -> c.path("key").asString() + "=" + c.path("ratio"))
                .containsExactlyElementsOf(man.path("criteria").valueStream()
                        .map(c -> c.path("key").asString() + "=" + c.path("ratio")).toList());
    }

    private JsonNode scoreOf(Tenant company, JsonNode offer, String firstName, byte[] cv) throws Exception {
        Map<String, Object> form = form(offer, firstName, firstName.toLowerCase() + "@exemple.ma", "yes");
        form.put("phone", "06 " + UUID.randomUUID().toString().replaceAll("\\D", "1").substring(0, 8));
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, cv).getStatus()).isEqualTo(202);
        String id = send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").valueStream()
                .filter(a -> a.path("firstName").asString().equals(firstName))
                .findFirst().orElseThrow().path("id").asString();
        await().atMost(Duration.ofSeconds(60))
                .untilAsserted(() -> send(company, get("/api/v1/applications/" + id + "/score"), null, 200));
        return send(company, get("/api/v1/applications/" + id + "/score"), null, 200);
    }

    /** Un CV d'une page : l'en-tête donné, puis la même expérience et les mêmes compétences. */
    private static byte[] cv(String... header) throws IOException {
        List<String> lines = new ArrayList<>(List.of(header).subList(0, header.length - 2));
        lines.addAll(List.of("Expériences professionnelles", header[1] + ", Atos - janvier 2024 - présent",
                "Formation", header[header.length - 2], "Compétences", "Java, Spring Boot, PostgreSQL", "Langues",
                header[header.length - 1]));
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

    private void enableQuestionnaire(Tenant company) throws Exception {
        JsonNode settings = send(company, get("/api/v1/company"), null, 200);
        send(company, put("/api/v1/company"), """
                {"name":"Atlas Répartition","defaultLocale":"fr","timezone":"%s","brandColor":"%s",
                 "retentionMonths":24,"equityQuestionnaire":true}"""
                .formatted(settings.path("timezone").asString(), settings.path("brandColor").asString()), 200);
    }

    private String apply(Tenant company, JsonNode offer, String firstName, String gender, String ageRange)
            throws Exception {
        Map<String, Object> form = form(offer, firstName,
                firstName.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma", "yes");
        form.put("phone", "07 " + UUID.randomUUID().toString().replaceAll("\\D", "1").substring(0, 8));
        form.put("gender", gender);
        form.put("ageRange", ageRange);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
        List<String> found = new ArrayList<>();
        send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").forEach(a -> {
                    if (a.path("firstName").asString().equals(firstName)) {
                        found.add(a.path("id").asString());
                    }
                });
        return found.getFirst();
    }

    private void score(Tenant company, List<String> applications, int... scores) {
        tenantScope.run(company.companyId(), () -> {
            for (int i = 0; i < scores.length; i++) {
                assertThat(jdbc.sql("update job_application set score = :score where id = :id")
                        .param("score", scores[i])
                        .param("id", UUID.fromString(applications.get(i)))
                        .update()).isEqualTo(1);
            }
        });
    }

    private long declarations(Tenant company) {
        long[] count = new long[1];
        tenantScope.run(company.companyId(),
                () -> count[0] = jdbc.sql("select count(*) from self_declaration").query(Long.class).single());
        return count[0];
    }

    /** Un membre de l'équipe, avec son jeton de connexion. */
    private JsonNode member(Tenant company, String role) throws Exception {
        String email = "membre-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        send(company, post("/api/v1/users"), json.writeValueAsString(Map.of("email", email, "fullName", "Membre",
                "role", role, "password", "motdepasse-123")), 201);
        return send(null, post("/api/v1/auth/login"),
                json.writeValueAsString(Map.of("email", email, "password", "motdepasse-123")), 200);
    }

    private static List<UUID> ids(List<String> first, List<String> second) {
        List<UUID> ids = new ArrayList<>();
        first.forEach(id -> ids.add(UUID.fromString(id)));
        second.forEach(id -> ids.add(UUID.fromString(id)));
        return ids;
    }

    private static JsonNode dimension(JsonNode report, String key) {
        for (JsonNode dimension : report.path("dimensions")) {
            if (dimension.path("key").asString().equals(key)) {
                return dimension;
            }
        }
        throw new AssertionError("Dimension absente : " + key);
    }
}

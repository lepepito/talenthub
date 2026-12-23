package ma.talenthub.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base des tests d'intégration : vrais PostgreSQL et Redis dans des conteneurs, partagés par
 * toutes les classes de test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"api", "worker", "test"})
public abstract class IntegrationTest {

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine")
            .withDatabaseName("talenthub")
            .withUsername("talenthub")
            .withPassword("talenthub")
            .withCopyFileToContainer(MountableFile.forClasspathResource("init-test-db.sql"),
                    "/docker-entrypoint-initdb.d/01-roles.sql");

    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine")
            .withExposedPorts(6379);

    protected static final GenericContainer<?> S3 = new GenericContainer<>("chrislusf/seaweedfs:4.59")
            .withEnv("AWS_ACCESS_KEY_ID", "talenthub")
            .withEnv("AWS_SECRET_ACCESS_KEY", "talenthub-secret")
            .withCommand("mini", "-dir=/data", "-webdav=false", "-admin.ui=false", "-mq.broker=false")
            .withExposedPorts(8333)
            .waitingFor(Wait.forHttp("/healthz").forPort(8333).forStatusCode(200));

    protected static final GenericContainer<?> MAILPIT = new GenericContainer<>("axllent/mailpit:v1.35")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/readyz").forPort(8025));

    protected static final ElasticsearchContainer SEARCH = new ElasticsearchContainer(DockerImageName
            .parse("elasticsearch:9.4.10")
            .asCompatibleSubstituteFor("docker.elastic.co/elasticsearch/elasticsearch"))
            .withEnv("xpack.security.enabled", "false")
            .withEnv("action.auto_create_index", "false")
            .withEnv("cluster.routing.allocation.disk.threshold_enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m");

    static {
        Startables.deepStart(POSTGRES, REDIS, S3, MAILPIT, SEARCH).join();
    }

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.elasticsearch.uris", () -> "http://" + SEARCH.getHttpHostAddress());
        registry.add("spring.datasource.username", () -> "talenthub_app");
        registry.add("spring.datasource.password", () -> "talenthub_app");
        registry.add("spring.flyway.user", POSTGRES::getUsername);
        registry.add("spring.flyway.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("talenthub.storage.endpoint",
                () -> "http://" + S3.getHost() + ":" + S3.getMappedPort(8333));
        registry.add("spring.mail.host", MAILPIT::getHost);
        registry.add("spring.mail.port", () -> MAILPIT.getMappedPort(1025));
        registry.add("talenthub.platform-admin.email", () -> PLATFORM_ADMIN);
        registry.add("talenthub.platform-admin.password", () -> PLATFORM_PASSWORD);
    }

    /** Compte de l'éditeur, créé au démarrage de l'application de test. */
    protected static final String PLATFORM_ADMIN = "editeur@talenthub.test";
    protected static final String PLATFORM_PASSWORD = "motdepasse-editeur";
    private static Tenant platform;

    /** Une seule connexion pour tous les tests : les connexions sont limitées par adresse. */
    protected synchronized Tenant platformAdmin() throws Exception {
        if (platform == null) {
            var response = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("email", PLATFORM_ADMIN,
                                    "password", PLATFORM_PASSWORD))))
                    .andReturn().getResponse();
            assertThat(response.getStatus()).as("%s", response.getContentAsString()).isEqualTo(200);
            JsonNode body = json.readTree(response.getContentAsString());
            platform = new Tenant(UUID.fromString(body.path("company").path("id").asString()),
                    body.path("company").path("slug").asString(),
                    UUID.fromString(body.path("user").path("id").asString()), PLATFORM_ADMIN,
                    body.path("accessToken").asString(), null);
        }
        return platform;
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    /** Une entreprise inscrite, avec le jeton de son administrateur. */
    public record Tenant(UUID companyId, String slug, UUID adminId, String email, String token, String refreshCookie) {
    }

    protected Tenant registerCompany(String name) throws Exception {
        return register(name, "EMPLOYER");
    }

    /** Un cabinet de recrutement. */
    protected Tenant registerAgency(String name) throws Exception {
        return register(name, "AGENCY");
    }

    private Tenant register(String name, String type) throws Exception {
        int n = SEQUENCE.incrementAndGet();
        String email = "admin" + n + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        var result = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("companyName", name, "companyType", type,
                                "fullName", "Admin " + name, "email", email, "password", "motdepasse-123"))))
                .andReturn().getResponse();
        if (result.getStatus() != 201) {
            throw new AssertionError("Inscription échouée : " + result.getStatus() + " " + result.getContentAsString());
        }
        JsonNode body = json.readTree(result.getContentAsString());
        return new Tenant(UUID.fromString(body.path("company").path("id").asString()),
                body.path("company").path("slug").asString(),
                UUID.fromString(body.path("user").path("id").asString()), email,
                body.path("accessToken").asString(), result.getCookie("th_refresh").getValue());
    }

    protected static <B extends AbstractMockHttpServletRequestBuilder<B>> B as(Tenant tenant, B request) {
        return request.header("Authorization", "Bearer " + tenant.token());
    }

    protected JsonNode read(String content) {
        return json.readTree(content);
    }

    /** Un fichier reconnu comme PDF par son contenu. */
    protected static final byte[] PDF =
            "%PDF-1.4\n1 0 obj<</Type/Catalog>>endobj\ntrailer<<>>\n%%EOF".getBytes(StandardCharsets.US_ASCII);

    /** Offre publiée, avec une question éliminatoire « Permis de travail ? » (réponse attendue : oui). */
    protected JsonNode publishedOffer(Tenant tenant, String title) throws Exception {
        String body = """
                {"title":%s,"description":"Description","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI","skills":[{"name":"Java","weight":5,"required":true}],
                 "questions":[{"label":"Permis de travail ?","type":"YES_NO","required":true,
                               "eliminatory":true,"acceptedAnswers":["yes"]}]}""".formatted(json.writeValueAsString(title));
        JsonNode offer = send(tenant, MockMvcRequestBuilders.post("/api/v1/offers"), body, 201);
        return send(tenant, MockMvcRequestBuilders.post("/api/v1/offers/" + offer.path("id").asString() + "/publish"),
                null, 200);
    }

    /** Requête authentifiée, avec le statut attendu ; rend le corps JSON (ou null s'il est vide). */
    protected JsonNode send(Tenant tenant, MockHttpServletRequestBuilder request, String body, int status)
            throws Exception {
        MockHttpServletRequestBuilder builder = tenant == null ? request : as(tenant, request);
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        var response = mvc.perform(builder).andReturn().getResponse();
        String content = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as("%s", content).isEqualTo(status);
        return content.isBlank() ? null : json.readTree(content);
    }

    /** Candidature envoyée depuis le site carrière ; rend la réponse brute. */
    protected MockHttpServletResponse apply(String companySlug, String offerSlug, Map<String, ?> application,
            byte[] cv) throws Exception {
        var request = MockMvcRequestBuilders
                .multipart("/api/v1/public/companies/" + companySlug + "/offers/" + offerSlug + "/applications")
                .file(new MockMultipartFile("application", "", MediaType.APPLICATION_JSON_VALUE,
                        json.writeValueAsBytes(application)));
        if (cv != null) {
            request.file(new MockMultipartFile("cv", "cv.pdf", "application/pdf", cv));
        }
        return mvc.perform(request).andReturn().getResponse();
    }

    /** Formulaire rempli et accepté, avec la bonne réponse à la question éliminatoire. */
    protected Map<String, Object> form(JsonNode offer, String firstName, String email, String answer) {
        Map<String, Object> form = new LinkedHashMap<>();
        form.put("firstName", firstName);
        form.put("lastName", "Bennani");
        form.put("email", email);
        form.put("phone", "06 12 34 56 78");
        form.put("consent", true);
        form.put("answers", Map.of(offer.path("questions").path(0).path("id").asString(), answer));
        return form;
    }

    // --- E-mails reçus (Mailpit) ---

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    protected List<String> subjects(String to) throws Exception {
        List<String> subjects = new ArrayList<>();
        read(mailpit("/api/v1/search?query=to:" + to)).path("messages")
                .forEach(m -> subjects.add(m.path("Subject").asString()));
        return subjects;
    }

    /** Attend l'e-mail dont le sujet commence ainsi, et le rend en entier. */
    protected JsonNode message(String to, String subject) throws Exception {
        List<String> found = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            found.clear();
            read(mailpit("/api/v1/search?query=to:" + to)).path("messages").forEach(m -> {
                if (m.path("Subject").asString().startsWith(subject)) {
                    found.add(m.path("ID").asString());
                }
            });
            assertThat(found).isNotEmpty();
        });
        return read(mailpit("/api/v1/message/" + found.getFirst()));
    }

    /** La partie d'un lien qui suit {@code path}, lue dans l'e-mail attendu. */
    protected String linkToken(String to, String subject, String path) throws Exception {
        Matcher matcher = Pattern.compile(Pattern.quote(path) + "([A-Za-z0-9._~-]+)")
                .matcher(message(to, subject).path("Text").asString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static String mailpit(String path) throws Exception {
        URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
        return HTTP.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).body();
    }
}

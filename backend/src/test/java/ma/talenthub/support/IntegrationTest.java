package ma.talenthub.support;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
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

    static {
        Startables.deepStart(POSTGRES, REDIS, S3, MAILPIT).join();
    }

    private static final AtomicInteger SEQUENCE = new AtomicInteger();

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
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
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    /** Une entreprise inscrite, avec le jeton de son administrateur. */
    public record Tenant(UUID companyId, String slug, UUID adminId, String email, String token, String refreshCookie) {
    }

    protected Tenant registerCompany(String name) throws Exception {
        int n = SEQUENCE.incrementAndGet();
        String email = "admin" + n + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        var result = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("companyName", name, "companyType", "EMPLOYER",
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

    protected static MockHttpServletRequestBuilder as(Tenant tenant, MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + tenant.token());
    }

    protected JsonNode read(String content) {
        return json.readTree(content);
    }
}

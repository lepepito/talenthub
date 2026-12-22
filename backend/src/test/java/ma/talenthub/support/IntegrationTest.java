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

    static {
        POSTGRES.start();
        REDIS.start();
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

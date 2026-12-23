package ma.talenthub.offers.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.LocalDate;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.AopTestUtils;
import tools.jackson.databind.JsonNode;

/** Une offre dont la date de clôture est passée se ferme toute seule (A5). */
class OfferClosingTaskIT extends IntegrationTest {

    @Autowired
    private OfferClosingTask task;
    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;

    @Test
    void anOfferPastItsClosingDateIsClosed() throws Exception {
        Tenant company = registerCompany("Offres Échues");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String id = offer.path("id").asString();
        // La date ne peut pas être saisie dans le passé : on fait comme si elle venait d'arriver.
        tenantScope.run(company.companyId(), () -> jdbc.sql("update offer set closes_on = :day where id = :id::uuid")
                .param("day", LocalDate.now().minusDays(2))
                .param("id", id)
                .update());

        // Sans le verrou : la tâche planifiée pourrait le tenir et le test ne vérifierait rien.
        AopTestUtils.<OfferClosingTask>getUltimateTargetObject(task).run();

        assertThat(send(company, get("/api/v1/offers/" + id), null, 200).path("status").asString())
                .isEqualTo("CLOSED");
        send(null, get("/api/v1/public/companies/" + company.slug() + "/offers/" + offer.path("slug").asString()),
                null, 404);
    }
}

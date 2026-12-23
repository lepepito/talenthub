package ma.talenthub.offers.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.JsonNode;

/** La liste publique des offres vient du cache Redis, propre à chaque entreprise, et suit les changements. */
class OpenOffersCacheIT extends IntegrationTest {

    @Autowired
    private TenantScope tenantScope;
    @Autowired
    private JdbcClient jdbc;

    @Test
    void theListIsKeptPerCompanyUntilAnOfferChanges() throws Exception {
        Tenant first = registerCompany("Cache Un");
        Tenant second = registerCompany("Cache Deux");
        JsonNode offer = publishedOffer(first, "Développeur Java");
        publishedOffer(second, "Comptable");
        assertThat(titles(first)).isEqualTo("Développeur Java");
        assertThat(titles(second)).isEqualTo("Comptable");

        // Un changement fait dans le dos de l'application ne se voit pas : la réponse vient bien du cache.
        tenantScope.run(first.companyId(), () -> jdbc.sql("update offer set title = 'Autre' where id = :id::uuid")
                .param("id", offer.path("id").asString())
                .update());
        assertThat(titles(first)).isEqualTo("Développeur Java");

        // Par l'application, la liste est oubliée aussitôt.
        send(first, post("/api/v1/offers/" + offer.path("id").asString() + "/close"), null, 200);
        assertThat(titles(first)).isEmpty();
        assertThat(titles(second)).isEqualTo("Comptable");
    }

    private String titles(Tenant company) throws Exception {
        JsonNode offers = send(null, get("/api/v1/public/companies/" + company.slug() + "/offers"), null, 200);
        return String.join(",", offers.values().stream().map(o -> o.path("title").asString()).toList());
    }
}

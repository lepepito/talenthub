package ma.talenthub.search.domain;

import static org.assertj.core.api.Assertions.assertThat;

import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;

/** Un index de recherche par entreprise, créé seulement quand elle a des candidats. */
class SearchBackfillIT extends IntegrationTest {

    @Autowired
    private SearchBackfill backfill;
    @Autowired
    private CandidateIndex index;

    @Test
    void aCompanyWithoutCandidatesGetsNoIndex() throws Exception {
        Tenant company = registerCompany("Sans candidats");

        // Sans le verrou : la tâche planifiée pourrait le tenir et le test ne vérifierait rien.
        AopTestUtils.<SearchBackfill>getUltimateTargetObject(backfill).run();

        assertThat(TenantContext.call(company.companyId(), () -> index.exists())).isFalse();
    }
}

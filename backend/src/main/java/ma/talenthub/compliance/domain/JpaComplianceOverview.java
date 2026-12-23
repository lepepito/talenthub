package ma.talenthub.compliance.domain;

import java.time.Clock;
import java.time.Duration;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.ComplianceOverview;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Transactional(readOnly = true)
class JpaComplianceOverview implements ComplianceOverview {

    private final PrivacyService privacy;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final Clock clock;

    JpaComplianceOverview(PrivacyService privacy, Candidates candidates, CompanyDirectory companies, Clock clock) {
        this.privacy = privacy;
        this.candidates = candidates;
        this.companies = companies;
        this.clock = clock;
    }

    @Override
    public Summary summary() {
        return new Summary(companies.get(TenantContext.require()).retentionMonths(),
                privacy.expiring(clock.instant().plus(Duration.ofDays(30))).size(), candidates.anonymizedCount());
    }
}

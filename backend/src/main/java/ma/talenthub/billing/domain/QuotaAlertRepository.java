package ma.talenthub.billing.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface QuotaAlertRepository extends JpaRepository<QuotaAlert, UUID> {

    boolean existsByCompanyIdAndMetricAndLevelAndPeriod(UUID companyId, String metric, int level, String period);
}

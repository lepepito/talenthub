package ma.talenthub.sharing.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Les profils reçus jamais traités sont effacés au terme de la durée de conservation du client. */
@Component
@Profile("worker")
class SharingRetentionTask {

    private static final Logger log = LoggerFactory.getLogger(SharingRetentionTask.class);

    private final CompanyDirectory companies;
    private final ReceivedProfileService received;
    private final TenantScope tenantScope;
    private final Clock clock;

    SharingRetentionTask(CompanyDirectory companies, ReceivedProfileService received, TenantScope tenantScope,
            Clock clock) {
        this.companies = companies;
        this.received = received;
        this.tenantScope = tenantScope;
        this.clock = clock;
    }

    @SchedulerLock(name = "sharing-retention", lockAtMostFor = "PT1H", lockAtLeastFor = "PT5M")
    @Scheduled(cron = "0 10 3 * * *")
    void run() {
        for (UUID companyId : companies.allCompanyIds()) {
            try {
                int erased = tenantScope.execute(companyId, () -> {
                    CompanyView company = companies.get(companyId);
                    Instant cutoff = clock.instant().atZone(ZoneId.of(company.timezone()))
                            .minusMonths(company.retentionMonths()).toInstant();
                    return received.purge(cutoff);
                });
                if (erased > 0) {
                    log.info("Profils reçus : {} effacé(s) à échéance, entreprise {}", erased, companyId);
                }
            } catch (RuntimeException e) {
                log.error("Purge des profils reçus impossible pour l'entreprise {}", companyId, e);
            }
        }
    }
}

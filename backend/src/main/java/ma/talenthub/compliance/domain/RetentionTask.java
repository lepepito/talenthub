package ma.talenthub.compliance.domain;

import java.time.Clock;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Purge quotidienne : efface les personnes dont la durée de conservation est écoulée (E2). */
@Component
@Profile("worker")
class RetentionTask {

    private static final Logger log = LoggerFactory.getLogger(RetentionTask.class);

    private final CompanyDirectory companies;
    private final PrivacyService privacy;
    private final Clock clock;

    RetentionTask(CompanyDirectory companies, PrivacyService privacy, Clock clock) {
        this.companies = companies;
        this.privacy = privacy;
        this.clock = clock;
    }

    @SchedulerLock(name = "retention", lockAtMostFor = "PT2H", lockAtLeastFor = "PT5M")
    @Scheduled(cron = "0 40 2 * * *")
    void run() {
        for (UUID companyId : companies.allCompanyIds()) {
            TenantContext.run(companyId, () -> {
                try {
                    int erased = privacy.purge(clock.instant());
                    if (erased > 0) {
                        log.info("Durée de conservation : {} candidat(s) effacé(s), entreprise {}", erased, companyId);
                    }
                } catch (RuntimeException e) {
                    log.error("Purge impossible pour l'entreprise {}", companyId, e);
                }
            });
        }
    }
}

package ma.talenthub.talent.domain;

import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Envoie les rappels de relance du jour, entreprise par entreprise. */
@Component
@Profile("worker")
class ReminderTask {

    private static final Logger log = LoggerFactory.getLogger(ReminderTask.class);

    private final CompanyDirectory companies;
    private final ReminderService reminders;

    ReminderTask(CompanyDirectory companies, ReminderService reminders) {
        this.companies = companies;
        this.reminders = reminders;
    }

    @SchedulerLock(name = "reminders", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    @Scheduled(initialDelayString = "PT4M", fixedDelayString = "PT1H")
    void remind() {
        for (UUID companyId : companies.allCompanyIds()) {
            TenantContext.run(companyId, () -> {
                try {
                    reminders.notifyDue();
                } catch (RuntimeException e) {
                    log.error("Rappels de relance : échec pour l'entreprise {}", companyId, e);
                }
            });
        }
    }
}

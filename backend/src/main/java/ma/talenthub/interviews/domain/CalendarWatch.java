package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.interviews.caldav.CalendarProperties;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Relit périodiquement les agendas pour les entretiens à venir. */
@Component
@Profile("worker")
class CalendarWatch {

    private static final Logger log = LoggerFactory.getLogger(CalendarWatch.class);

    private final CompanyDirectory companies;
    private final TenantScope tenantScope;
    private final InterviewRepository interviews;
    private final CalendarSync sync;
    private final CalendarProperties properties;
    private final Clock clock;

    CalendarWatch(CompanyDirectory companies, TenantScope tenantScope, InterviewRepository interviews,
            CalendarSync sync, CalendarProperties properties, Clock clock) {
        this.companies = companies;
        this.tenantScope = tenantScope;
        this.interviews = interviews;
        this.sync = sync;
        this.properties = properties;
        this.clock = clock;
    }

    @SchedulerLock(name = "calendar-watch", lockAtMostFor = "PT10M")
    @Scheduled(fixedDelayString = "${talenthub.calendar.sync-interval}",
            initialDelayString = "${talenthub.calendar.sync-interval}")
    void run() {
        Instant now = clock.instant();
        for (UUID companyId : companies.allCompanyIds()) {
            var due = tenantScope.execute(companyId,
                    () -> interviews.findToCheck(now, now.minus(properties.syncInterval().dividedBy(2))));
            for (UUID id : due) {
                try {
                    TenantContext.run(companyId, () -> sync.sync(id));
                } catch (RuntimeException e) {
                    log.error("Synchronisation des agendas impossible pour l'entretien {}", id, e);
                }
            }
        }
    }
}

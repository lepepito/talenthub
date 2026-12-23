package ma.talenthub.offers.domain;

import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Clôture automatiquement les offres arrivées à leur date (A5). */
@Component
@Profile("worker")
class OfferClosingTask {

    private static final Logger log = LoggerFactory.getLogger(OfferClosingTask.class);

    private final CompanyDirectory companies;
    private final TenantScope tenantScope;
    private final OfferService offers;

    OfferClosingTask(CompanyDirectory companies, TenantScope tenantScope, OfferService offers) {
        this.companies = companies;
        this.tenantScope = tenantScope;
        this.offers = offers;
    }

    @SchedulerLock(name = "offer-closing", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    @Scheduled(cron = "0 5 * * * *")
    void run() {
        for (UUID companyId : companies.allCompanyIds()) {
            try {
                tenantScope.run(companyId, offers::closeExpired);
            } catch (RuntimeException e) {
                log.error("Clôture des offres impossible pour l'entreprise {}", companyId, e);
            }
        }
    }
}

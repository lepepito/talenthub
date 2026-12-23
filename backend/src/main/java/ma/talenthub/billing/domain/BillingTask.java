package ma.talenthub.billing.domain;

import java.util.UUID;
import java.util.function.Consumer;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Facturation récurrente et alertes, entreprise par entreprise. Tout est sans effet si rien n'est dû. */
@Component
@Profile("worker")
class BillingTask {

    private static final Logger log = LoggerFactory.getLogger(BillingTask.class);

    private final CompanyDirectory companies;
    private final SubscriptionService subscriptions;
    private final SubscriptionAlerts alerts;

    BillingTask(CompanyDirectory companies, SubscriptionService subscriptions, SubscriptionAlerts alerts) {
        this.companies = companies;
        this.subscriptions = subscriptions;
        this.alerts = alerts;
    }

    @SchedulerLock(name = "invoicing", lockAtMostFor = "PT30M", lockAtLeastFor = "PT5M")
    @Scheduled(initialDelayString = "PT2M", fixedDelayString = "PT1H")
    void invoice() {
        forEachCompany("Facturation", companyId -> {
            var numbers = subscriptions.issueDueInvoices();
            if (!numbers.isEmpty()) {
                log.info("Factures émises pour l'entreprise {} : {}", companyId, numbers);
            }
        });
    }

    @SchedulerLock(name = "quota-alerts", lockAtMostFor = "PT10M", lockAtLeastFor = "PT5M")
    @Scheduled(initialDelayString = "PT3M", fixedDelayString = "PT15M")
    void alert() {
        forEachCompany("Alertes de quota", companyId -> alerts.check());
    }

    private void forEachCompany(String what, Consumer<UUID> work) {
        for (UUID companyId : companies.allCompanyIds()) {
            TenantContext.run(companyId, () -> {
                try {
                    work.accept(companyId);
                } catch (RuntimeException e) {
                    log.error("{} : échec pour l'entreprise {}", what, companyId, e);
                }
            });
        }
    }
}

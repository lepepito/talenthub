package ma.talenthub.billing.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prévient les administrateurs quand un quota approche, ou quand l'essai se termine. */
@Service
@Transactional
public class SubscriptionAlerts {

    private static final int TRIAL_NOTICE_DAYS = 3;

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final QuotaAlertRepository alerts;
    private final UsageMeter meter;
    private final BillingNotifier notifier;
    private final Clock clock;

    SubscriptionAlerts(SubscriptionRepository subscriptions, PlanRepository plans, QuotaAlertRepository alerts,
            UsageMeter meter, BillingNotifier notifier, Clock clock) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.alerts = alerts;
        this.meter = meter;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** Pour l'entreprise courante : une seule alerte par ressource, seuil et mois. */
    public void check() {
        Subscription subscription = subscriptions.lock(TenantContext.require()).orElse(null);
        if (subscription == null || subscription.getStatus() == SubscriptionStatus.SUSPENDED) {
            return;
        }
        LocalDate today = meter.today();
        String month = YearMonth.from(today).toString();
        Plan plan = plans.findById(subscription.getPlanCode()).orElseThrow();
        for (Metric metric : Metric.values()) {
            Integer limit = plan.limit(metric);
            long used = limit == null ? 0 : meter.current(metric);
            int level = BillingRules.alertLevel(used, limit);
            if (level > 0 && remember(subscription.getCompanyId(), metric.name(), level, month)) {
                // Limite atteinte d'emblée : l'alerte « bientôt » n'a plus lieu d'être envoyée ensuite.
                if (level == 100) {
                    remember(subscription.getCompanyId(), metric.name(), BillingRules.WARNING, month);
                }
                notifier.quota(plan, metric, used, limit, level);
            }
        }
        LocalDate end = subscription.getTrialEndsOn();
        if (subscription.getStatus() == SubscriptionStatus.TRIAL && end != null) {
            long left = ChronoUnit.DAYS.between(today, end);
            if (left >= 0 && left <= TRIAL_NOTICE_DAYS
                    && remember(subscription.getCompanyId(), "TRIAL", BillingRules.WARNING,
                            YearMonth.from(end).toString())) {
                notifier.trialEnding(end);
            }
        }
    }

    private boolean remember(UUID companyId, String metric, int level, String period) {
        if (alerts.existsByCompanyIdAndMetricAndLevelAndPeriod(companyId, metric, level, period)) {
            return false;
        }
        alerts.save(new QuotaAlert(companyId, metric, level, period, clock.instant()));
        return true;
    }
}

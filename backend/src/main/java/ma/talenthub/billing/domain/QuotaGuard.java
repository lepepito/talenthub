package ma.talenthub.billing.domain;

import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Applique les limites du forfait là où les autres modules le demandent. */
@Component
class QuotaGuard implements Quotas {

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final UsageMeter meter;

    QuotaGuard(SubscriptionRepository subscriptions, PlanRepository plans, UsageMeter meter) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.meter = meter;
    }

    @Override
    @Transactional
    public void requireRoom(Metric metric) {
        Subscription subscription = subscriptions.lock(TenantContext.require()).orElseThrow();
        if (subscription.getStatus() == SubscriptionStatus.SUSPENDED) {
            throw ApiException.conflict("subscription.suspended",
                    "L'abonnement est suspendu : contactez l'équipe TalentHub");
        }
        if (subscription.trialExpired(meter.today())) {
            throw ApiException.conflict("subscription.trial_ended",
                    "L'essai gratuit est terminé : choisissez un forfait pour continuer");
        }
        Plan plan = plans.findById(subscription.getPlanCode()).orElseThrow();
        if (reached(plan, metric)) {
            throw metric == Metric.USERS
                    ? ApiException.conflict("quota.users", "Le forfait ne permet pas plus de comptes actifs")
                    : ApiException.conflict("quota.offers", "Le forfait ne permet pas plus d'offres publiées");
        }
        // Les candidatures déjà là ne sont jamais refusées ; au-delà du volume, on ne publie plus.
        if (metric == Metric.OFFERS && reached(plan, Metric.APPLICATIONS)) {
            throw ApiException.conflict("quota.applications",
                    "Le volume de candidatures du mois est atteint : publication possible le mois prochain");
        }
    }

    private boolean reached(Plan plan, Metric metric) {
        Integer limit = plan.limit(metric);
        return limit != null && meter.current(metric) >= limit;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean acceptingApplications() {
        return subscriptions.findByCompanyId(TenantContext.require())
                .map(subscription -> subscription.getStatus() != SubscriptionStatus.SUSPENDED)
                .orElse(true);
    }
}

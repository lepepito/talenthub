package ma.talenthub.billing.domain;

import ma.talenthub.identity.CompanyRegistered;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Chaque nouvelle entreprise commence par un essai gratuit. */
@Component
class TrialListener {

    private final SubscriptionService subscriptions;

    TrialListener(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @EventListener
    void on(CompanyRegistered event) {
        subscriptions.startTrial(event.companyId());
    }
}

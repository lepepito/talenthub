package ma.talenthub.offers.domain;

import java.time.Instant;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.UsageSource;
import org.springframework.stereotype.Component;

/** Offres actuellement publiées, pour le quota du forfait. */
@Component
class OfferUsage implements UsageSource {

    private final OfferRepository offers;

    OfferUsage(OfferRepository offers) {
        this.offers = offers;
    }

    @Override
    public Metric metric() {
        return Metric.OFFERS;
    }

    @Override
    public long current(Instant monthStart) {
        return offers.countByStatus(OfferStatus.PUBLISHED);
    }
}

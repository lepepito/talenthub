package ma.talenthub.offers;

import java.util.UUID;

/** Les critères de sélection d'une offre ont changé : les scores de ses candidatures sont à revoir. */
public record OfferCriteriaChanged(UUID offerId) {
}

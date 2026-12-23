package ma.talenthub.offers;

import java.util.UUID;

/**
 * Nouvelle offre (créée ou dupliquée), pour préparer son pipeline.
 *
 * @param copiedFromId offre d'origine en cas de duplication, sinon {@code null}
 */
public record OfferCreated(UUID offerId, UUID copiedFromId) {
}

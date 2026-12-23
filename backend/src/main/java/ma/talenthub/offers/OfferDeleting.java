package ma.talenthub.offers;

import java.util.UUID;

/**
 * Publié avant la suppression d'un brouillon, dans la même transaction : un module qui y rattache
 * des données peut s'y opposer en levant une erreur.
 */
public record OfferDeleting(UUID offerId) {
}

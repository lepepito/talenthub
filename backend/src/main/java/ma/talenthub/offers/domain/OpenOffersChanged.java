package ma.talenthub.offers.domain;

import java.util.UUID;

/** La liste publique des offres d'une entreprise n'est plus à jour. */
record OpenOffersChanged(UUID companyId) {
}

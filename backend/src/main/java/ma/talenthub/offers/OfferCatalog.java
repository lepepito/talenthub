package ma.talenthub.offers;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Lecture des offres de l'entreprise courante, pour les autres modules. */
public interface OfferCatalog {

    OfferView get(UUID id);

    /** Offre publiée et encore ouverte aux candidatures. */
    Optional<OfferView> findOpen(String slug);

    Map<UUID, OfferView> byIds(Collection<UUID> ids);
}

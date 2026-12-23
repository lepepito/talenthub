package ma.talenthub.identity;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Carnet des clients du cabinet courant : les offres d'un cabinet s'y rattachent. */
public interface AgencyClients {

    /** Nom de chacun de ces clients, s'il est dans le carnet de l'entreprise courante. */
    Map<UUID, String> names(Collection<UUID> ids);
}

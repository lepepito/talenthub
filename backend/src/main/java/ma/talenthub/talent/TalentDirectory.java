package ma.talenthub.talent;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Étiquettes et viviers des candidats, pour la recherche. */
public interface TalentDirectory {

    record Labels(List<String> tags, List<UUID> pools) {

        public static final Labels NONE = new Labels(List.of(), List.of());
    }

    Map<UUID, Labels> labels(Collection<UUID> candidateIds);

    /** Noms des viviers de l'entreprise, par identifiant. */
    Map<UUID, String> poolNames();
}

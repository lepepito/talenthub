package ma.talenthub.candidates;

import java.util.UUID;

/** Le candidat a modifié ses coordonnées depuis son espace. */
public record ProfileUpdated(UUID candidateId) {
}

package ma.talenthub.applications;

import java.util.Optional;
import java.util.UUID;

/** Session d'un candidat connecté à son espace ; fournie par le module « Espace candidat ». */
public interface CandidateSessions {

    /** Le candidat connecté avec ce jeton dans l'entreprise courante, ou vide. */
    Optional<UUID> candidateOf(String sessionToken);
}

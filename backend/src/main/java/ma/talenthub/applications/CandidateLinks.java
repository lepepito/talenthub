package ma.talenthub.applications;

import java.util.Optional;
import java.util.UUID;

/** Liens personnels des candidats (suivi sans compte), pour les pages publiques des autres modules. */
public interface CandidateLinks {

    record Link(UUID tenantId, UUID applicationId, int version) {
    }

    /** Lecture d'un lien authentique. Ne touche pas à la base. */
    Optional<Link> read(String token);

    /** La candidature visée, après fusion éventuelle ; à appeler dans l'entreprise du lien. */
    ApplicationRef resolve(Link link);
}

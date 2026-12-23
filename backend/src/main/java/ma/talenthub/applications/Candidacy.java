package ma.talenthub.applications;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Une candidature dans le parcours d'une personne.
 *
 * @param documentId CV joint, ou {@code null}
 * @param answers    réponses aux questions de l'offre
 */
public record Candidacy(UUID id, UUID offerId, UUID documentId, ApplicationStatus status, Instant appliedAt,
        Availability availability, String coverLetter, List<String> answers) {
}

package ma.talenthub.applications;

import java.time.Instant;
import java.util.UUID;

/**
 * Une candidature telle que le candidat la voit dans son espace.
 *
 * @param trackingToken jeton de la page de suivi personnelle
 */
public record CandidateApplication(UUID id, String offerTitle, PublicStatus status, Instant appliedAt,
        Instant updatedAt, String trackingToken) {
}

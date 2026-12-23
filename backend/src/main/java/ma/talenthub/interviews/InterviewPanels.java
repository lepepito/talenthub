package ma.talenthub.interviews;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Qui participe à quels entretiens, pour les modules qui les complètent. */
public interface InterviewPanels {

    /** Une place dans un entretien non annulé ; {@code startsAt} nul tant qu'aucun créneau n'est confirmé. */
    record Seat(UUID applicationId, UUID stageId, UUID userId, InterviewStatus status, Instant startsAt) {
    }

    List<Seat> ofApplication(UUID applicationId);

    List<Seat> ofUser(UUID userId);
}

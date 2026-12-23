package ma.talenthub.candidates;

import java.util.UUID;

/** Une fusion vient d'être annulée : {@code restoredId} redevient une personne distincte de {@code keptId}. */
public record CandidatesSplit(UUID keptId, UUID restoredId) {
}

package ma.talenthub.talent;

import java.util.UUID;

/** Les étiquettes ou les viviers d'un candidat ont changé. */
public record CandidateLabelsChanged(UUID candidateId) {
}

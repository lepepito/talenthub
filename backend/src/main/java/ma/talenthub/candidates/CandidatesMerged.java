package ma.talenthub.candidates;

import java.util.UUID;

/** Deux profils viennent d'être réunis : {@code absorbedId} ne désigne plus une personne distincte. */
public record CandidatesMerged(UUID keptId, UUID absorbedId) {
}

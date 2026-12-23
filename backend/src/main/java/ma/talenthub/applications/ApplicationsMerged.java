package ma.talenthub.applications;

import java.util.UUID;

/** Fusion de doublons : les données liées à la candidature fermée suivent la candidature gardée. */
public record ApplicationsMerged(UUID keptApplicationId, UUID mergedApplicationId) {
}

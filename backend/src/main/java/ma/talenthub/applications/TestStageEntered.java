package ma.talenthub.applications;

import java.util.UUID;

/** La candidature arrive à une étape qui envoie un test. */
public record TestStageEntered(UUID applicationId, UUID stageId, UUID assessmentId) {
}

package ma.talenthub.applications;

import java.util.UUID;

/**
 * Une candidature vue par les autres modules.
 *
 * @param documentId     CV joint, ou {@code null}
 * @param expectedSalary prétentions indiquées par le candidat, ou {@code null}
 * @param stageId        étape actuelle du pipeline
 * @param locale         langue du candidat (fr, ar, en)
 */
public record ApplicationRef(UUID id, UUID offerId, UUID candidateId, UUID documentId, ApplicationStatus status,
        Integer expectedSalary, UUID stageId, String locale) {
}

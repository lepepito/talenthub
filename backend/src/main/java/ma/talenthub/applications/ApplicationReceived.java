package ma.talenthub.applications;

import java.util.UUID;

/**
 * Nouvelle candidature, déposée en ligne ou ajoutée par un recruteur.
 *
 * @param documentId CV joint, ou {@code null}
 */
public record ApplicationReceived(UUID applicationId, UUID candidateId, UUID offerId, UUID documentId) {
}

package ma.talenthub.messaging;

import java.time.Instant;
import java.util.UUID;

/** Message envoyé à un candidat, tel qu'il apparaît dans l'historique. */
public record MessageView(UUID id, String templateKey, String toEmail, String subject, String body,
        MessageStatus status, Instant queuedAt, Instant sentAt, UUID sentBy) {
}

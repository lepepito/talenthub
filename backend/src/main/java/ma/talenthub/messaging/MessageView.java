package ma.talenthub.messaging;

import java.time.Instant;
import java.util.UUID;

/**
 * Un échange avec un candidat : message envoyé ({@code OUTBOUND}) ou sa réponse ({@code INBOUND}).
 * Une réponse n'a ni modèle, ni objet, ni état d'envoi.
 *
 * @param readAt pour une réponse, le moment où l'équipe l'a lue
 */
public record MessageView(UUID id, Direction direction, String templateKey, String toEmail, String subject,
        String body, MessageStatus status, Instant queuedAt, Instant sentAt, UUID sentBy, Instant readAt) {

    public enum Direction {
        OUTBOUND,
        INBOUND
    }
}

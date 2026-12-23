package ma.talenthub.messaging.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.messaging.MessageStatus;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "message")
public class Message extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID candidateId;
    private String templateKey;
    private String toEmail;
    private String toName;
    private String locale;
    private String subject;
    private String body;
    /** Texte complet d'un message confidentiel, chiffré, effacé une fois l'envoi réglé. */
    private byte[] sealedBody;
    /** Invitation iCalendar jointe, ou {@code null}. */
    private String calendar;
    private String calendarMethod;
    @Enumerated(EnumType.STRING)
    private MessageStatus status;
    private String error;
    private Instant sentAt;
    private UUID sentBy;

    protected Message() {
    }

    Message(UUID applicationId, UUID candidateId, String templateKey, String toEmail, String toName, String locale,
            String subject, String body, UUID sentBy) {
        this.applicationId = applicationId;
        this.candidateId = candidateId;
        this.templateKey = templateKey;
        this.toEmail = toEmail;
        this.toName = toName;
        this.locale = locale;
        this.subject = subject;
        this.body = body;
        this.sentBy = sentBy;
        this.status = MessageStatus.QUEUED;
    }

    void attach(Messaging.Invitation invitation) {
        this.calendar = invitation.ics();
        this.calendarMethod = invitation.method();
    }

    String calendar() {
        return calendar;
    }

    String calendarMethod() {
        return calendarMethod;
    }

    void seal(byte[] box) {
        this.sealedBody = box;
    }

    byte[] sealedBody() {
        return sealedBody;
    }

    void markSent(Instant at) {
        this.sealedBody = null;
        this.status = MessageStatus.SENT;
        this.sentAt = at;
        this.error = null;
    }

    void markFailed(String reason) {
        this.sealedBody = null;
        this.status = MessageStatus.FAILED;
        this.error = reason.length() > 2000 ? reason.substring(0, 2000) : reason;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    MessageStatus status() {
        return status;
    }

    String toEmail() {
        return toEmail;
    }

    String toName() {
        return toName;
    }

    String locale() {
        return locale;
    }

    String subject() {
        return subject;
    }

    String body() {
        return body;
    }

    UUID sentBy() {
        return sentBy;
    }

    /** Envoyé à l'équipe à propos du candidat, et non au candidat. */
    boolean isToStaff() {
        return templateKey != null && templateKey.startsWith("staff-");
    }

    MessageView toView() {
        return new MessageView(getId(), MessageView.Direction.OUTBOUND, templateKey, toEmail, subject, body, status,
                getCreatedAt(), sentAt, sentBy, null);
    }
}

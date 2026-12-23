package ma.talenthub.messaging.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Réponse écrite par un candidat. */
@Entity
@Table(name = "candidate_message")
public class CandidateReply extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID candidateId;
    private String body;
    private Instant readAt;
    private UUID readBy;

    protected CandidateReply() {
    }

    CandidateReply(UUID applicationId, UUID candidateId, String body) {
        this.applicationId = applicationId;
        this.candidateId = candidateId;
        this.body = body;
    }

    void markRead(UUID userId, Instant at) {
        if (readAt == null) {
            readAt = at;
            readBy = userId;
        }
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    String body() {
        return body;
    }

    MessageView toView() {
        return new MessageView(getId(), MessageView.Direction.INBOUND, null, null, null, body, null, getCreatedAt(),
                getCreatedAt(), null, readAt);
    }
}

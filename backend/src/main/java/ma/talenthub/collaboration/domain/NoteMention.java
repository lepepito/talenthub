package ma.talenthub.collaboration.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "note_mention")
class NoteMention extends TenantOwnedEntity {

    private UUID noteId;
    private UUID userId;
    private Instant readAt;

    protected NoteMention() {
    }

    NoteMention(UUID noteId, UUID userId) {
        this.noteId = noteId;
        this.userId = userId;
    }

    void read(Instant now) {
        if (readAt == null) {
            readAt = now;
        }
    }

    UUID noteId() {
        return noteId;
    }

    UUID userId() {
        return userId;
    }

    boolean unread() {
        return readAt == null;
    }
}

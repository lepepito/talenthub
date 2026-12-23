package ma.talenthub.collaboration.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "note")
class Note extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID authorId;
    private String body;

    protected Note() {
    }

    Note(UUID applicationId, UUID authorId, String body) {
        this.applicationId = applicationId;
        this.authorId = authorId;
        this.body = body;
    }

    /** Fusion de candidatures : la note suit celle qui est gardée. */
    void moveTo(UUID otherApplicationId) {
        this.applicationId = otherApplicationId;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID authorId() {
        return authorId;
    }

    String body() {
        return body;
    }
}

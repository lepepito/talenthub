package ma.talenthub.talent.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "reminder")
class Reminder extends TenantOwnedEntity {

    private UUID candidateId;
    private UUID applicationId;
    private UUID assigneeId;
    private LocalDate dueOn;
    private String note;
    private UUID createdBy;
    private Instant notifiedAt;
    private Instant doneAt;
    private UUID doneBy;

    protected Reminder() {
    }

    Reminder(UUID candidateId, UUID applicationId, UUID assigneeId, LocalDate dueOn, String note, UUID createdBy) {
        this.candidateId = candidateId;
        this.applicationId = applicationId;
        this.assigneeId = assigneeId;
        this.dueOn = dueOn;
        this.note = note;
        this.createdBy = createdBy;
    }

    void done(UUID userId, Instant now) {
        if (doneAt == null) {
            doneAt = now;
            doneBy = userId;
        }
    }

    void notified(Instant now) {
        notifiedAt = now;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    UUID candidateId() {
        return candidateId;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID assigneeId() {
        return assigneeId;
    }

    LocalDate dueOn() {
        return dueOn;
    }

    String note() {
        return note;
    }

    UUID createdBy() {
        return createdBy;
    }

    Instant doneAt() {
        return doneAt;
    }
}

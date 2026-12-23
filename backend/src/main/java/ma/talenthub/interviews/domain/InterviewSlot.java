package ma.talenthub.interviews.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.interviews.SlotStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "interview_slot")
class InterviewSlot extends TenantOwnedEntity {

    private UUID interviewId;
    private Instant startsAt;
    private Instant endsAt;
    @Enumerated(EnumType.STRING)
    private SlotStatus status = SlotStatus.OFFERED;

    protected InterviewSlot() {
    }

    InterviewSlot(UUID interviewId, Instant startsAt, Instant endsAt) {
        this.interviewId = interviewId;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
    }

    void status(SlotStatus next) {
        this.status = next;
    }

    UUID interviewId() {
        return interviewId;
    }

    Instant startsAt() {
        return startsAt;
    }

    Instant endsAt() {
        return endsAt;
    }

    SlotStatus status() {
        return status;
    }
}

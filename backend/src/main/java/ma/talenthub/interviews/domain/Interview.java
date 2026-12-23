package ma.talenthub.interviews.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.InterviewMode;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "interview")
class Interview extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID stageId;
    @Enumerated(EnumType.STRING)
    private InterviewMode mode;
    private String location;
    private int durationMinutes;
    private String note;
    @Enumerated(EnumType.STRING)
    private InterviewStatus status;
    @Enumerated(EnumType.STRING)
    private Attention attention;
    private Instant startsAt;
    private Instant endsAt;
    private String candidateTimeZone;
    private String candidateMessage;
    private int sequence;
    private UUID createdBy;
    private Instant confirmedAt;
    private Instant cancelledAt;
    private Instant remindedAt;
    private Instant checkedAt;

    protected Interview() {
    }

    Interview(UUID applicationId, UUID stageId, InterviewMode mode, String location, int durationMinutes, String note,
            UUID createdBy) {
        this.applicationId = applicationId;
        this.stageId = stageId;
        this.mode = mode;
        this.location = location;
        this.durationMinutes = durationMinutes;
        this.note = note;
        this.createdBy = createdBy;
        this.status = InterviewStatus.PROPOSED;
    }

    void note(String text) {
        this.note = text;
    }

    void confirm(Instant start, Instant end, Instant now) {
        this.status = InterviewStatus.CONFIRMED;
        this.startsAt = start;
        this.endsAt = end;
        this.confirmedAt = now;
        this.attention = null;
        this.remindedAt = null;
        this.checkedAt = null;
    }

    /** Nouvel horaire d'un entretien confirmé. */
    void reschedule(Instant start, Instant end) {
        this.startsAt = start;
        this.endsAt = end;
        this.durationMinutes = (int) Duration.between(start, end).toMinutes();
        this.sequence++;
        this.attention = null;
        this.remindedAt = null;
        this.checkedAt = null;
    }

    /** Retour à la proposition de créneaux (nouveaux créneaux). */
    void proposeAgain() {
        if (status == InterviewStatus.CONFIRMED) {
            this.sequence++;
        }
        this.status = InterviewStatus.PROPOSED;
        this.startsAt = null;
        this.endsAt = null;
        this.confirmedAt = null;
        this.attention = null;
        this.candidateMessage = null;
        this.remindedAt = null;
    }

    void cancel(Instant now) {
        this.status = InterviewStatus.CANCELLED;
        this.cancelledAt = now;
        this.attention = null;
        this.sequence++;
    }

    /** Retire les textes écrits par le candidat ou sur lui. L'horaire et le format restent. */
    void eraseText() {
        this.note = null;
        this.candidateMessage = null;
        this.candidateTimeZone = null;
        this.attention = null;
    }

    void flag(Attention reason) {
        this.attention = reason;
    }

    void candidateSays(Attention reason, String message) {
        this.attention = reason;
        this.candidateMessage = message;
    }

    void candidateTimeZone(String zone) {
        this.candidateTimeZone = zone;
    }

    void moveTo(UUID application) {
        this.applicationId = application;
    }

    void reminded(Instant at) {
        this.remindedAt = at;
    }

    void checked(Instant at) {
        this.checkedAt = at;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID stageId() {
        return stageId;
    }

    InterviewMode mode() {
        return mode;
    }

    String location() {
        return location;
    }

    int durationMinutes() {
        return durationMinutes;
    }

    String note() {
        return note;
    }

    InterviewStatus status() {
        return status;
    }

    Attention attention() {
        return attention;
    }

    Instant startsAt() {
        return startsAt;
    }

    Instant endsAt() {
        return endsAt;
    }

    String candidateTimeZone() {
        return candidateTimeZone;
    }

    String candidateMessage() {
        return candidateMessage;
    }

    int sequence() {
        return sequence;
    }

    UUID createdBy() {
        return createdBy;
    }

    Instant remindedAt() {
        return remindedAt;
    }

    Instant checkedAt() {
        return checkedAt;
    }

    /** Identifiant de l'événement dans les agendas et les invitations. */
    String uid() {
        return "entretien-" + getId() + "@talenthub";
    }
}

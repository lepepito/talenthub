package ma.talenthub.sharing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Demande de transmission d'un candidat à un client, chez le cabinet. */
@Entity
@Table(name = "profile_share")
public class ProfileShare extends TenantOwnedEntity {

    public enum Status {
        /** Le candidat n'a pas encore répondu. */
        REQUESTED,
        ACCEPTED,
        DECLINED,
        /** Annulée par le cabinet ou devenue sans objet, avant toute réponse. */
        CANCELLED,
        /** Accord repris après coup : le client efface ce qu'il a reçu. */
        WITHDRAWN
    }

    private UUID partnershipId;
    private UUID clientId;
    private UUID candidateId;
    private UUID documentId;
    private String presentation;
    @Enumerated(EnumType.STRING)
    private Status status;
    private UUID requestedBy;
    private Instant expiresAt;
    private Instant answeredAt;
    private Instant withdrawnAt;
    private Instant deliveredAt;

    protected ProfileShare() {
    }

    ProfileShare(Partnership partnership, UUID candidateId, UUID documentId, String presentation, UUID requestedBy,
            Instant expiresAt) {
        this.partnershipId = partnership.getId();
        this.clientId = partnership.getClientId();
        this.candidateId = candidateId;
        this.documentId = documentId;
        this.presentation = presentation;
        this.status = Status.REQUESTED;
        this.requestedBy = requestedBy;
        this.expiresAt = expiresAt;
    }

    boolean expired(Instant now) {
        return status == Status.REQUESTED && !expiresAt.isAfter(now);
    }

    void accept(Instant now) {
        this.status = Status.ACCEPTED;
        this.answeredAt = now;
    }

    void decline(Instant now) {
        this.status = Status.DECLINED;
        this.answeredAt = now;
    }

    void cancel(Instant now) {
        this.status = Status.CANCELLED;
        this.answeredAt = now;
    }

    void withdraw(Instant now) {
        this.status = Status.WITHDRAWN;
        this.withdrawnAt = now;
    }

    void delivered(Instant now) {
        this.deliveredAt = now;
    }

    /** La personne est effacée : il ne reste que les dates et le client. */
    void forget() {
        this.presentation = null;
        this.documentId = null;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    public UUID getPartnershipId() {
        return partnershipId;
    }

    public UUID getClientId() {
        return clientId;
    }

    public UUID getCandidateId() {
        return candidateId;
    }

    public UUID getDocumentId() {
        return documentId;
    }

    public String getPresentation() {
        return presentation;
    }

    public Status getStatus() {
        return status;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getAnsweredAt() {
        return answeredAt;
    }

    public Instant getWithdrawnAt() {
        return withdrawnAt;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }
}

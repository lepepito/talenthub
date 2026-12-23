package ma.talenthub.evaluations.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/**
 * Ce qu'une personne a reçu ou choisi pour une étape : une demande d'avis, ou la consultation des
 * avis des autres sans donner le sien, qui l'empêche ensuite d'évaluer.
 */
@Entity
@Table(name = "evaluation_access")
class EvaluationAccess extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID stageId;
    private UUID userId;
    private UUID requestedBy;
    private Instant requestedAt;
    private Instant revealedAt;

    protected EvaluationAccess() {
    }

    EvaluationAccess(UUID applicationId, UUID stageId, UUID userId) {
        this.applicationId = applicationId;
        this.stageId = stageId;
        this.userId = userId;
    }

    void request(UUID by, Instant at) {
        this.requestedBy = by;
        this.requestedAt = at;
    }

    void reveal(Instant at) {
        this.revealedAt = at;
    }

    void moveTo(UUID application) {
        this.applicationId = application;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID stageId() {
        return stageId;
    }

    UUID userId() {
        return userId;
    }

    UUID requestedBy() {
        return requestedBy;
    }

    Instant requestedAt() {
        return requestedAt;
    }

    boolean requested() {
        return requestedAt != null;
    }

    boolean revealed() {
        return revealedAt != null;
    }
}

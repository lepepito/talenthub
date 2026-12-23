package ma.talenthub.hiring.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.hiring.DecisionOutcome;
import ma.talenthub.hiring.DecisionStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Une décision collégiale sur une candidature : les avis, puis la conclusion. */
@Entity
@Table(name = "hiring_decision")
public class HiringDecision extends TenantOwnedEntity {

    private UUID applicationId;
    @Enumerated(EnumType.STRING)
    private DecisionStatus status;
    private String question;
    private UUID openedBy;
    @Enumerated(EnumType.STRING)
    private DecisionOutcome outcome;
    private String conclusion;
    private UUID decidedBy;
    private Instant decidedAt;

    protected HiringDecision() {
    }

    HiringDecision(UUID applicationId, String question, UUID openedBy) {
        this.applicationId = applicationId;
        this.status = DecisionStatus.OPEN;
        this.question = question;
        this.openedBy = openedBy;
    }

    void conclude(DecisionOutcome outcome, String conclusion, UUID by, Instant at) {
        this.status = DecisionStatus.DECIDED;
        this.outcome = outcome;
        this.conclusion = conclusion;
        this.decidedBy = by;
        this.decidedAt = at;
    }

    void cancel() {
        this.status = DecisionStatus.CANCELLED;
    }

    void moveTo(UUID keptApplicationId) {
        this.applicationId = keptApplicationId;
    }

    /** Effacement des données du candidat : les textes libres parlent de lui. */
    void forget() {
        this.question = null;
        this.conclusion = null;
    }

    public UUID getApplicationId() {
        return applicationId;
    }

    public DecisionStatus getStatus() {
        return status;
    }

    public String getQuestion() {
        return question;
    }

    public UUID getOpenedBy() {
        return openedBy;
    }

    public DecisionOutcome getOutcome() {
        return outcome;
    }

    public String getConclusion() {
        return conclusion;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}

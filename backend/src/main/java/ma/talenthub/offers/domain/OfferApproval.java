package ma.talenthub.offers.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.IntStream;
import ma.talenthub.offers.ApprovalDecision;
import ma.talenthub.offers.ApprovalStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Demande de validation d'une offre : les étapes se décident une à une, dans l'ordre. */
@Entity
@Table(name = "offer_approval")
public class OfferApproval extends TenantOwnedEntity {

    private UUID offerId;
    @Enumerated(EnumType.STRING)
    private ApprovalStatus status;
    private UUID requestedBy;
    private String note;
    private Integer budget;
    private String currency;
    private String fingerprint;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<ApprovalStep> steps = new ArrayList<>();
    private UUID currentApproverId;
    private boolean offerChanged;
    private Instant decidedAt;

    protected OfferApproval() {
    }

    OfferApproval(UUID offerId, UUID requestedBy, String note, Integer budget, String currency, String fingerprint,
            List<ApprovalStep> steps) {
        this.offerId = offerId;
        this.status = ApprovalStatus.PENDING;
        this.requestedBy = requestedBy;
        this.note = note;
        this.budget = budget;
        this.currency = currency;
        this.fingerprint = fingerprint;
        this.steps = new ArrayList<>(steps);
        this.currentApproverId = steps.getFirst().approverId();
    }

    /** L'étape qui attend une décision. */
    public OptionalInt currentStep() {
        return status != ApprovalStatus.PENDING
                ? OptionalInt.empty()
                : IntStream.range(0, steps.size())
                        .filter(i -> steps.get(i).decision() == ApprovalDecision.PENDING)
                        .findFirst();
    }

    /** Enregistre la décision de l'étape en cours ; rend vrai quand la demande est terminée. */
    boolean decide(boolean approve, String comment, Instant at) {
        int index = currentStep().orElseThrow(() -> new IllegalStateException("Demande terminée"));
        ApprovalStep step = steps.get(index);
        List<ApprovalStep> updated = new ArrayList<>(steps);
        updated.set(index, new ApprovalStep(step.name(), step.approverId(),
                approve ? ApprovalDecision.APPROVED : ApprovalDecision.REJECTED, comment, at));
        steps = updated;
        if (approve && index + 1 < steps.size()) {
            currentApproverId = steps.get(index + 1).approverId();
            return false;
        }
        status = approve ? ApprovalStatus.APPROVED : ApprovalStatus.REJECTED;
        currentApproverId = null;
        decidedAt = at;
        return true;
    }

    void cancel(boolean becauseOfferChanged, Instant at) {
        status = ApprovalStatus.CANCELLED;
        offerChanged = becauseOfferChanged;
        currentApproverId = null;
        decidedAt = at;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public ApprovalStatus getStatus() {
        return status;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public String getNote() {
        return note;
    }

    public Integer getBudget() {
        return budget;
    }

    public String getCurrency() {
        return currency;
    }

    String getFingerprint() {
        return fingerprint;
    }

    public List<ApprovalStep> getSteps() {
        return List.copyOf(steps);
    }

    public UUID getCurrentApproverId() {
        return currentApproverId;
    }

    public boolean isOfferChanged() {
        return offerChanged;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}

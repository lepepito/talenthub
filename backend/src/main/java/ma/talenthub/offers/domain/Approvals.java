package ma.talenthub.offers.domain;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.talenthub.offers.ApprovalDecision;
import ma.talenthub.offers.ApprovalStatus;
import ma.talenthub.offers.ContractType;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.SalaryPeriod;
import ma.talenthub.offers.WorkMode;

/** Données échangées pour le circuit de validation. */
public final class Approvals {

    public record RuleInput(@NotBlank @Size(max = 80) String name, @NotNull UUID approverId) {
    }

    public record Rule(String name, UUID approverId, String approverName, boolean approverActive) {
    }

    /** @param budget budget annuel prévu pour le poste, dans la devise de l'offre */
    public record RequestInput(@Size(max = 1000) String note, @Min(0) @Max(1_000_000_000) Integer budget) {
    }

    public record StepView(String name, UUID approverId, String approverName, ApprovalDecision decision,
            String comment, Instant decidedAt) {
    }

    /**
     * @param currentStep  étape en attente, ou nul si la demande est terminée
     * @param offerChanged annulée parce que le poste a été modifié
     */
    public record ApprovalView(UUID id, UUID offerId, ApprovalStatus status, UUID requestedBy, String requestedByName,
            Instant requestedAt, String note, Integer budget, String currency, List<StepView> steps,
            Integer currentStep, Instant decidedAt, boolean offerChanged, boolean canDecide) {
    }

    /**
     * @param required    l'entreprise a un circuit de validation
     * @param publishable rien n'empêche la publication du point de vue de la validation
     * @param outdated    validée, mais le poste a changé depuis
     */
    public record OfferState(boolean required, boolean publishable, boolean outdated, ApprovalView approval) {
    }

    /** Ce qu'une personne du circuit voit de l'offre, même sans accès au reste. */
    public record OfferSummary(UUID id, String title, OfferStatus status, String department, String city,
            String country, WorkMode workMode, ContractType contractType, Integer durationMonths, Integer salaryMin,
            Integer salaryMax, String salaryCurrency, SalaryPeriod salaryPeriod, String description,
            LocalDate closesOn, String recruiterName, String managerName) {
    }

    public record Detail(ApprovalView approval, OfferSummary offer) {
    }

    public record Pending(UUID id, UUID offerId, String offerTitle, String stepName, String requestedByName,
            Instant requestedAt) {
    }

    private Approvals() {
    }

    static OfferSummary summary(OfferView offer, String recruiter, String manager) {
        return new OfferSummary(offer.id(), offer.title(), offer.status(), offer.department(), offer.city(),
                offer.country(), offer.workMode(), offer.contractType(), offer.durationMonths(), offer.salaryMin(),
                offer.salaryMax(), offer.salaryCurrency(), offer.salaryPeriod(), offer.description(),
                offer.closesOn(), recruiter, manager);
    }
}

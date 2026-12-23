package ma.talenthub.hiring.domain;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.talenthub.hiring.DecisionOutcome;
import ma.talenthub.hiring.DecisionStatus;
import ma.talenthub.hiring.LetterStatus;
import ma.talenthub.hiring.VoteChoice;
import ma.talenthub.offers.SalaryPeriod;

/** Entrées et vues de la décision d'embauche et de la lettre d'offre. */
public final class Hiring {

    static final String LANGUAGES = "fr|en|ar";

    private Hiring() {
    }

    public record OpenInput(@NotEmpty @Size(max = 10) List<@NotNull UUID> participantIds,
            @Size(max = 500) String question) {
    }

    public record VoteInput(@NotNull VoteChoice choice, @Size(max = 2000) String comment) {
    }

    public record ConclusionInput(@NotNull DecisionOutcome outcome, @Size(max = 2000) String conclusion) {
    }

    /** @param voted vrai dès que la personne a répondu, même quand son avis reste caché */
    public record VoteView(UUID userId, String name, boolean voted, VoteChoice choice, String comment,
            Instant votedAt) {
    }

    /**
     * @param othersHidden les avis des autres se montreront après le mien
     */
    public record DecisionView(UUID id, UUID applicationId, DecisionStatus status, String question,
            String openedByName, Instant openedAt, DecisionOutcome outcome, String conclusion, String decidedByName,
            Instant decidedAt, List<VoteView> votes, boolean canVote, boolean canConclude, boolean othersHidden) {
    }

    public record PendingVote(UUID decisionId, UUID applicationId, UUID offerId, String offerTitle,
            String candidateName, String openedByName, Instant openedAt) {
    }

    public record TemplateInput(@NotBlank @Size(max = 120) String name,
            @NotNull @Pattern(regexp = LANGUAGES) String locale,
            @NotBlank @Size(max = 20000) String body) {
    }

    /** {@code id} nul : modèle fourni par la plateforme. */
    public record TemplateView(UUID id, String name, String locale, String body) {
    }

    /** Ce que le recruteur saisit pour remplir un modèle ; {@code templateId} nul : le modèle fourni. */
    public record LetterTerms(UUID templateId, @NotNull @Pattern(regexp = LANGUAGES) String locale,
            @NotNull LocalDate startDate, @NotNull @Min(0) @Max(100_000_000) Integer salary,
            @NotBlank @Pattern(regexp = "[A-Z]{3}") String currency, @NotNull SalaryPeriod period,
            @Size(max = 200) String trialPeriod, @Size(max = 200) String location, @NotNull LocalDate respondBy,
            @NotBlank @Size(max = 120) String signatoryName, @Size(max = 120) String signatoryRole) {
    }

    public record LetterInput(@NotNull @Pattern(regexp = LANGUAGES) String locale,
            @NotBlank @Size(max = 20000) String content, @NotNull LocalDate respondBy) {
    }

    public record Text(String content) {
    }

    public record LetterView(UUID id, UUID applicationId, String locale, LetterStatus status, String content,
            LocalDate respondBy, String createdByName, Instant createdAt, Instant sentAt, Instant viewedAt,
            Instant signedAt, Instant declinedAt, String declineReason, String signerName) {
    }

    /** La lettre telle que le candidat la voit depuis son lien. */
    public record SigningView(String companyName, String companySlug, String brandColor, String locale,
            String firstName, String offerTitle, String content, LocalDate respondBy, LetterStatus status,
            Instant signedAt, Instant declinedAt, String maskedEmail) {
    }

    public record SignInput(@NotBlank @Pattern(regexp = "\\d{6}") String code,
            @NotBlank @Size(max = 200) String fullName, @AssertTrue boolean accept) {
    }

    public record DeclineInput(@NotBlank @Pattern(regexp = "\\d{6}") String code, @Size(max = 1000) String reason) {
    }
}

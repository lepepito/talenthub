package ma.talenthub.assessments.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.assessments.AssessmentStatus;
import ma.talenthub.assessments.QuestionType;

/** Entrées et vues des tests en ligne. */
public final class AssessmentViews {

    static final String LANGUAGES = "fr|en|ar";

    private AssessmentViews() {
    }

    public record OptionInput(@Size(max = 40) String id, @NotBlank @Size(max = 500) String label, boolean correct) {
    }

    public record QuestionInput(@Size(max = 40) String id, @NotNull QuestionType type,
            @NotBlank @Size(max = 4000) String prompt, @Min(1) @Max(100) int points,
            @Size(max = 10) List<@Valid @NotNull OptionInput> options, @Size(max = 30) String codeLanguage,
            @Size(max = 10000) String starterCode) {
    }

    public record AssessmentInput(@NotBlank @Size(max = 150) String title, @Size(max = 3000) String instructions,
            @NotNull @Pattern(regexp = LANGUAGES) String language, @Min(1) @Max(240) int durationMinutes,
            @Min(1) @Max(100) Integer passScore,
            @NotEmpty @Size(max = 50) List<@Valid @NotNull QuestionInput> questions) {
    }

    /** @param automatic vrai quand aucune question n'attend de correcteur */
    public record AssessmentSummary(UUID id, String title, String language, int durationMinutes, Integer passScore,
            int questionCount, int totalPoints, boolean automatic) {
    }

    public record AssessmentView(UUID id, String title, String instructions, String language, int durationMinutes,
            Integer passScore, List<Question> questions) {
    }

    public record SendInput(@NotNull UUID assessmentId, @Min(1) @Max(30) Integer validDays,
            @Min(0) @Max(100) Integer extraTimePercent) {
    }

    /**
     * @param status état du moment, expiration comprise
     * @param passed {@code null} sans note ou sans seuil
     */
    public record SessionSummary(UUID id, UUID assessmentId, String title, AssessmentStatus status, Instant sentAt,
            String sentByName, Instant expiresAt, Instant startedAt, Instant submittedAt, Integer score,
            Integer passScore, Boolean passed, int durationMinutes, int extraTimePercent) {
    }

    /** La copie : questions avec les bonnes réponses, réponses du candidat, notes. */
    public record SessionView(SessionSummary summary, UUID applicationId, UUID offerId, String candidateName,
            List<Question> questions, Map<String, Answer> answers, Map<String, Grade> grades, String gradingComment,
            String gradedByName, Instant gradedAt, boolean canGrade) {
    }

    public record GradeInput(@NotBlank @Size(max = 40) String questionId, @NotNull @DecimalMin("0") BigDecimal points,
            @Size(max = 1000) String comment) {
    }

    public record GradingInput(@NotNull @Size(max = 50) List<@Valid @NotNull GradeInput> grades,
            @Size(max = 2000) String comment) {
    }

    public record ToGrade(UUID sessionId, UUID applicationId, UUID offerId, String offerTitle, String candidateName,
            String title, Instant submittedAt) {
    }

    // --- Côté candidat : jamais les bonnes réponses. ---

    public record PublicOption(String id, String label) {
    }

    public record PublicQuestion(String id, QuestionType type, String prompt, int points, List<PublicOption> options,
            String codeLanguage, String starterCode) {
    }

    /**
     * La page de passation. Les questions n'arrivent qu'une fois le test commencé.
     *
     * @param language   langue du contenu du test
     * @param locale     langue du candidat
     * @param serverTime pour un compte à rebours juste, même sur un appareil mal réglé
     */
    public record TakingView(String companySlug, String companyName, String brandColor, String locale,
            String firstName, String offerTitle, String title, String instructions, String language,
            int durationMinutes, int questionCount, AssessmentStatus status, Instant expiresAt, Instant dueAt,
            Instant serverTime, List<PublicQuestion> questions, Map<String, Answer> answers) {
    }

    public record AnswersInput(@NotNull @Size(max = 50) Map<String, Answer> answers) {
    }

    /** Un test sur la page de suivi du candidat ; {@code url} seulement tant qu'il peut le passer. */
    public record CandidateTest(UUID id, String title, AssessmentStatus status, int durationMinutes,
            Instant expiresAt, Instant submittedAt, String url) {
    }
}

package ma.talenthub.assessments.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.assessments.AssessmentStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Un test envoyé à un candidat, de l'envoi à la note. Le temps est compté par le serveur : après
 * {@code dueAt} (plus un délai de grâce pour le réseau), rien n'est plus accepté.
 */
@Entity
@Table(name = "assessment_session")
class AssessmentSession extends TenantOwnedEntity {

    /** Une réponse partie à l'heure peut arriver un peu après. */
    static final Duration GRACE = Duration.ofSeconds(30);

    private UUID assessmentId;
    private UUID applicationId;
    private UUID stageId;
    @Enumerated(EnumType.STRING)
    private AssessmentStatus status;
    @JdbcTypeCode(SqlTypes.JSON)
    private Content content;
    private String locale;
    private int durationMinutes;
    private int extraTimePercent;
    private Integer passScore;
    private UUID sentBy;
    private Instant sentAt;
    private Instant expiresAt;
    private Instant startedAt;
    private Instant dueAt;
    private Instant submittedAt;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Answer> answers;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Grade> grades;
    private Integer score;
    private String gradingComment;
    private UUID gradedBy;
    private Instant gradedAt;

    protected AssessmentSession() {
    }

    AssessmentSession(Assessment assessment, UUID applicationId, UUID stageId, String locale, int extraTimePercent,
            UUID sentBy, Instant now, Instant expiresAt) {
        this.assessmentId = assessment.getId();
        this.applicationId = applicationId;
        this.stageId = stageId;
        this.content = assessment.content();
        this.locale = locale;
        // Temps supplémentaire arrondi à la minute supérieure.
        this.durationMinutes = (assessment.durationMinutes() * (100 + extraTimePercent) + 99) / 100;
        this.extraTimePercent = extraTimePercent;
        this.passScore = assessment.passScore();
        this.sentBy = sentBy;
        this.sentAt = now;
        this.expiresAt = expiresAt;
        this.status = AssessmentStatus.SENT;
    }

    /** L'état à l'instant {@code now}, expiration et fin du temps comprises. */
    AssessmentStatus statusAt(Instant now) {
        if (status == AssessmentStatus.SENT && !now.isBefore(expiresAt)) {
            return AssessmentStatus.EXPIRED;
        }
        return status;
    }

    boolean overdue(Instant now) {
        return status == AssessmentStatus.STARTED && now.isAfter(dueAt.plus(GRACE));
    }

    /** Une réponse reçue à {@code now} est encore dans les temps. */
    boolean accepting(Instant now) {
        return status == AssessmentStatus.STARTED && !now.isAfter(dueAt.plus(GRACE));
    }

    void start(Instant now) {
        this.status = AssessmentStatus.STARTED;
        this.startedAt = now;
        this.dueAt = now.plus(Duration.ofMinutes(durationMinutes));
        this.answers = new LinkedHashMap<>();
    }

    /** Remplace les réponses des questions présentes ; les autres restent. */
    void answer(Map<String, Answer> update) {
        Map<String, Answer> merged = new LinkedHashMap<>(answers);
        update.forEach((question, answer) -> {
            if (answer.empty()) {
                merged.remove(question);
            } else {
                merged.put(question, answer);
            }
        });
        this.answers = merged;
    }

    /** Remise, à l'heure ou à la fin du temps : les choix sont notés aussitôt. */
    void submit(Instant now) {
        this.submittedAt = now.isAfter(dueAt) ? dueAt : now;
        this.grades = Grading.automatic(content.questions(), answers);
        this.status = AssessmentStatus.SUBMITTED;
        if (Grading.complete(content.questions(), grades)) {
            finish(null, submittedAt);
        }
    }

    /** Correction à la main : {@code scores} complète les notes existantes. */
    void grade(Map<String, Grade> scores, String comment, UUID grader, Instant now) {
        Map<String, Grade> merged = new LinkedHashMap<>(grades);
        merged.putAll(scores);
        this.grades = merged;
        this.gradingComment = comment;
        if (Grading.complete(content.questions(), merged)) {
            finish(grader, now);
        }
    }

    private void finish(UUID grader, Instant now) {
        this.score = Grading.score(content.questions(), grades);
        this.status = AssessmentStatus.GRADED;
        this.gradedBy = grader;
        this.gradedAt = now;
    }

    Boolean passed() {
        return score == null || passScore == null ? null : score >= passScore;
    }

    boolean open() {
        return status == AssessmentStatus.SENT || status == AssessmentStatus.STARTED;
    }

    void cancel() {
        if (open()) {
            this.status = AssessmentStatus.CANCELLED;
        }
    }

    void expire() {
        if (status == AssessmentStatus.SENT) {
            this.status = AssessmentStatus.EXPIRED;
        }
    }

    void moveTo(UUID application) {
        this.applicationId = application;
    }

    /** Effacement des données du candidat : il ne reste que la note et les dates, sans texte. */
    void forget() {
        cancel();
        this.answers = null;
        this.gradingComment = null;
        if (grades != null) {
            Map<String, Grade> withoutComments = new LinkedHashMap<>();
            grades.forEach((question, grade) -> withoutComments.put(question, new Grade(grade.points(), null)));
            this.grades = withoutComments;
        }
    }

    UUID assessmentId() {
        return assessmentId;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID stageId() {
        return stageId;
    }

    AssessmentStatus status() {
        return status;
    }

    Content content() {
        return content;
    }

    List<Question> questions() {
        return content.questions();
    }

    String locale() {
        return locale;
    }

    int durationMinutes() {
        return durationMinutes;
    }

    int extraTimePercent() {
        return extraTimePercent;
    }

    Integer passScore() {
        return passScore;
    }

    UUID sentBy() {
        return sentBy;
    }

    Instant sentAt() {
        return sentAt;
    }

    Instant expiresAt() {
        return expiresAt;
    }

    Instant startedAt() {
        return startedAt;
    }

    Instant dueAt() {
        return dueAt;
    }

    Instant submittedAt() {
        return submittedAt;
    }

    Map<String, Answer> answers() {
        return answers == null ? Map.of() : answers;
    }

    Map<String, Grade> grades() {
        return grades == null ? Map.of() : grades;
    }

    Integer score() {
        return score;
    }

    String gradingComment() {
        return gradingComment;
    }

    UUID gradedBy() {
        return gradedBy;
    }

    Instant gradedAt() {
        return gradedAt;
    }
}

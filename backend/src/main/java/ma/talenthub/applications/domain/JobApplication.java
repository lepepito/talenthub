package ma.talenthub.applications.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.Availability;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.KnockoutStatus;
import ma.talenthub.applications.RejectionReason;
import ma.talenthub.applications.StageKind;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OptimisticLock;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "job_application")
@DynamicUpdate
public class JobApplication extends TenantOwnedEntity {

    private UUID offerId;
    private UUID candidateId;
    private UUID stageId;
    @Enumerated(EnumType.STRING)
    private ApplicationStatus status;
    @Enumerated(EnumType.STRING)
    private ApplicationSource source;
    private String sourceDetail;
    private UUID cvDocumentId;
    private String coverLetter;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Answer> answers = new ArrayList<>();
    @Enumerated(EnumType.STRING)
    private KnockoutStatus knockoutStatus;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<KnockoutReason> knockoutReasons = new ArrayList<>();
    private String locale;
    private int trackingVersion;
    private Instant appliedAt;
    private Instant stageChangedAt;
    private Instant updatedAt;
    @Enumerated(EnumType.STRING)
    private RejectionReason rejectionReason;
    private String rejectionComment;
    /**
     * Recalculé en arrière-plan : un nouveau score ne change pas la version, pour ne pas faire échouer
     * l'action d'un recruteur au même moment. {@code @DynamicUpdate} évite que cette action réécrive
     * l'ancien score.
     */
    @OptimisticLock(excluded = true)
    private Integer score;
    private UUID mergedInto;
    private Integer expectedSalary;
    @Enumerated(EnumType.STRING)
    private Availability availability;

    protected JobApplication() {
    }

    JobApplication(UUID offerId, UUID candidateId, UUID stageId, ApplicationSource source, String sourceDetail,
            UUID cvDocumentId, String coverLetter, List<Answer> answers, List<KnockoutReason> failures, String locale,
            Instant now) {
        this.offerId = offerId;
        this.candidateId = candidateId;
        this.stageId = stageId;
        this.status = ApplicationStatus.ACTIVE;
        this.source = source;
        this.sourceDetail = sourceDetail;
        this.cvDocumentId = cvDocumentId;
        this.coverLetter = coverLetter;
        this.answers = new ArrayList<>(answers);
        this.knockoutStatus = failures.isEmpty() ? KnockoutStatus.PASSED : KnockoutStatus.TO_REVIEW;
        this.knockoutReasons = new ArrayList<>(failures);
        this.locale = locale;
        this.trackingVersion = 1;
        this.appliedAt = now;
        this.stageChangedAt = now;
        this.updatedAt = now;
    }

    /** Fusion de profils : une autre candidature à la même offre est gardée à la place. */
    void mergeInto(UUID kept, Instant now) {
        this.status = ApplicationStatus.MERGED;
        this.mergedInto = kept;
        this.updatedAt = now;
    }

    void reassignCandidate(UUID candidate) {
        this.candidateId = candidate;
    }

    boolean isOpen() {
        return status == ApplicationStatus.ACTIVE || status == ApplicationStatus.HIRED;
    }

    void moveTo(Stage stage, Instant now) {
        this.stageId = stage.getId();
        this.status = stage.getKind() == StageKind.HIRED ? ApplicationStatus.HIRED : ApplicationStatus.ACTIVE;
        this.stageChangedAt = now;
        this.updatedAt = now;
    }

    void reject(RejectionReason reason, String comment, Instant now) {
        this.status = ApplicationStatus.REJECTED;
        this.rejectionReason = reason;
        this.rejectionComment = comment;
        if (reason == RejectionReason.KNOCKOUT && knockoutStatus == KnockoutStatus.TO_REVIEW) {
            this.knockoutStatus = KnockoutStatus.CONFIRMED;
        }
        this.updatedAt = now;
    }

    void preferences(Integer expectedSalary, Availability availability) {
        this.expectedSalary = expectedSalary;
        this.availability = availability;
    }

    /**
     * Nouveau score. Un critère exigé non rempli met la candidature « à vérifier » ; elle le redevient
     * si un critère apparaît après qu'un recruteur l'a gardée.
     */
    void applyScore(Integer score, List<KnockoutReason> unmet) {
        this.score = score;
        if (!isOpen()) {
            return;
        }
        List<String> previous = knockoutReasons.stream().map(r -> r.kind() + ":" + r.label()).toList();
        List<KnockoutReason> reasons = new ArrayList<>(knockoutReasons.stream()
                .filter(r -> r.kind() == KnockoutReason.Kind.QUESTION)
                .toList());
        reasons.addAll(unmet);
        this.knockoutReasons = reasons;
        if (reasons.isEmpty()) {
            if (knockoutStatus == KnockoutStatus.TO_REVIEW) {
                this.knockoutStatus = KnockoutStatus.PASSED;
            }
        } else if (knockoutStatus == KnockoutStatus.PASSED || knockoutStatus == KnockoutStatus.OVERRIDDEN
                && unmet.stream().anyMatch(r -> !previous.contains(r.kind() + ":" + r.label()))) {
            this.knockoutStatus = KnockoutStatus.TO_REVIEW;
        }
    }

    /**
     * Retire ce que le candidat a écrit ou ce qui a été écrit sur lui. Restent l'offre, les étapes, le
     * statut, la source, le score et les dates, pour les statistiques. Les liens de suivi cessent de
     * fonctionner.
     */
    void erase() {
        this.sourceDetail = null;
        this.cvDocumentId = null;
        this.coverLetter = null;
        this.answers = new ArrayList<>();
        this.knockoutReasons = new ArrayList<>();
        this.rejectionComment = null;
        this.expectedSalary = null;
        this.availability = null;
        this.trackingVersion++;
    }

    public Integer getScore() {
        return score;
    }

    public Integer getExpectedSalary() {
        return expectedSalary;
    }

    public Availability getAvailability() {
        return availability;
    }

    void reopen(Stage stage, Instant now) {
        this.rejectionReason = null;
        this.rejectionComment = null;
        if (knockoutStatus == KnockoutStatus.CONFIRMED) {
            this.knockoutStatus = KnockoutStatus.TO_REVIEW;
        }
        moveTo(stage, now);
    }

    void keepDespiteKnockout(Instant now) {
        this.knockoutStatus = KnockoutStatus.OVERRIDDEN;
        this.updatedAt = now;
    }

    void detachCv() {
        this.cvDocumentId = null;
    }

    void withdraw(Instant now) {
        this.status = ApplicationStatus.WITHDRAWN;
        this.updatedAt = now;
    }

    public UUID getOfferId() {
        return offerId;
    }

    public UUID getCandidateId() {
        return candidateId;
    }

    public UUID getStageId() {
        return stageId;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public ApplicationSource getSource() {
        return source;
    }

    public String getSourceDetail() {
        return sourceDetail;
    }

    public UUID getCvDocumentId() {
        return cvDocumentId;
    }

    public String getCoverLetter() {
        return coverLetter;
    }

    public List<Answer> getAnswers() {
        return answers;
    }

    public KnockoutStatus getKnockoutStatus() {
        return knockoutStatus;
    }

    public List<KnockoutReason> getKnockoutReasons() {
        return knockoutReasons;
    }

    public String getLocale() {
        return locale;
    }

    public int getTrackingVersion() {
        return trackingVersion;
    }

    public Instant getAppliedAt() {
        return appliedAt;
    }

    public Instant getStageChangedAt() {
        return stageChangedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public RejectionReason getRejectionReason() {
        return rejectionReason;
    }

    public String getRejectionComment() {
        return rejectionComment;
    }

    UUID getMergedInto() {
        return mergedInto;
    }
}

package ma.talenthub.evaluations.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.evaluations.Recommendation;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** L'évaluation d'une candidature à une étape par une personne ; figée une fois envoyée. */
@Entity
@Table(name = "evaluation")
class Evaluation extends TenantOwnedEntity {

    private UUID applicationId;
    private UUID stageId;
    private String stageName;
    private UUID evaluatorId;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Rating> ratings = new ArrayList<>();
    private String comment;
    @Enumerated(EnumType.STRING)
    private Recommendation recommendation;
    private Instant submittedAt;
    private Instant updatedAt;

    protected Evaluation() {
    }

    Evaluation(UUID applicationId, UUID stageId, UUID evaluatorId) {
        this.applicationId = applicationId;
        this.stageId = stageId;
        this.evaluatorId = evaluatorId;
    }

    void write(String stageName, List<Rating> ratings, String comment, Recommendation recommendation, Instant now) {
        this.stageName = stageName;
        this.ratings = new ArrayList<>(ratings);
        this.comment = comment;
        this.recommendation = recommendation;
        this.updatedAt = now;
    }

    void submit(Instant now) {
        this.submittedAt = now;
    }

    /** Fusion de doublons : l'évaluation suit la candidature gardée. */
    void moveTo(UUID application) {
        this.applicationId = application;
    }

    /** Effacement des données : les textes libres disparaissent, les notes restent pour les statistiques. */
    void eraseText() {
        this.comment = null;
        this.ratings = new ArrayList<>(ratings.stream()
                .map(r -> new Rating(r.criterionId(), r.label(), r.weight(), r.score(), null))
                .toList());
    }

    /** Moyenne des critères notés, pondérée, sur 4 ; {@code null} sans aucune note. */
    Double score() {
        int weights = 0;
        int points = 0;
        for (Rating rating : ratings) {
            if (rating.score() != null) {
                weights += rating.weight();
                points += rating.weight() * rating.score();
            }
        }
        return weights == 0 ? null : Math.round(points * 10.0 / weights) / 10.0;
    }

    boolean submitted() {
        return submittedAt != null;
    }

    UUID applicationId() {
        return applicationId;
    }

    UUID stageId() {
        return stageId;
    }

    String stageName() {
        return stageName;
    }

    UUID evaluatorId() {
        return evaluatorId;
    }

    List<Rating> ratings() {
        return List.copyOf(ratings);
    }

    String comment() {
        return comment;
    }

    Recommendation recommendation() {
        return recommendation;
    }

    Instant submittedAt() {
        return submittedAt;
    }

    Instant updatedAt() {
        return updatedAt;
    }
}

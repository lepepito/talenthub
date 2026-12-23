package ma.talenthub.matching.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Score d'une candidature, ses critères et les corrections du recruteur. */
@Entity
@Table(name = "match_score")
class MatchScore extends TenantOwnedEntity {

    private UUID applicationId;
    /** Score après corrections ; {@code null} si aucun critère n'est évaluable. */
    private Integer score;
    /** Score de la machine seule, gardé pour l'audit. */
    private Integer computedScore;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Criterion> criteria = List.of();
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, ScoreCorrection> corrections = new LinkedHashMap<>();
    private int modelVersion;
    private Instant computedAt;

    protected MatchScore() {
    }

    MatchScore(UUID applicationId) {
        this.applicationId = applicationId;
    }

    void compute(List<Criterion> evaluated, int version, Instant now) {
        this.criteria = List.copyOf(evaluated);
        this.modelVersion = version;
        this.computedAt = now;
        refresh();
    }

    void correct(String key, ScoreCorrection correction) {
        Map<String, ScoreCorrection> updated = new LinkedHashMap<>(corrections);
        if (correction == null) {
            updated.remove(key);
        } else {
            updated.put(key, correction);
        }
        this.corrections = updated;
        refresh();
    }

    private void refresh() {
        this.computedScore = weighted(Map.of());
        this.score = weighted(corrections);
    }

    private Integer weighted(Map<String, ScoreCorrection> applied) {
        double total = 0;
        double weights = 0;
        for (Criterion criterion : criteria) {
            Double ratio = effective(criterion, applied);
            if (ratio != null) {
                total += criterion.weight() * ratio;
                weights += criterion.weight();
            }
        }
        return weights == 0 ? null : (int) Math.round(100 * total / weights);
    }

    private static Double effective(Criterion criterion, Map<String, ScoreCorrection> applied) {
        ScoreCorrection correction = applied.get(criterion.key());
        return correction == null ? criterion.ratio() : Double.valueOf(correction.ratio());
    }

    Double effective(Criterion criterion) {
        return effective(criterion, corrections);
    }

    /** Critères éliminatoires non remplis ; quand le recruteur a jugé, son avis l'emporte. */
    List<Criterion> unmet() {
        return criteria.stream()
                .filter(c -> {
                    ScoreCorrection correction = corrections.get(c.key());
                    return correction == null ? c.unmet() : c.required() && correction.ratio() < 1;
                })
                .toList();
    }

    UUID getApplicationId() {
        return applicationId;
    }

    Integer getScore() {
        return score;
    }

    Integer getComputedScore() {
        return computedScore;
    }

    List<Criterion> getCriteria() {
        return criteria;
    }

    Map<String, ScoreCorrection> getCorrections() {
        return corrections;
    }

    int getModelVersion() {
        return modelVersion;
    }

    Instant getComputedAt() {
        return computedAt;
    }
}

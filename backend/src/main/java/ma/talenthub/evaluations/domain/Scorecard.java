package ma.talenthub.evaluations.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** La grille d'une étape, telle que l'équipe l'a réglée. */
@Entity
@Table(name = "scorecard")
class Scorecard extends TenantOwnedEntity {

    private UUID offerId;
    private UUID stageId;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<Criterion> criteria = new ArrayList<>();
    private UUID updatedBy;
    private Instant updatedAt;

    protected Scorecard() {
    }

    Scorecard(UUID offerId, UUID stageId) {
        this.offerId = offerId;
        this.stageId = stageId;
    }

    void write(List<Criterion> criteria, UUID by, Instant at) {
        this.criteria = new ArrayList<>(criteria);
        this.updatedBy = by;
        this.updatedAt = at;
    }

    UUID stageId() {
        return stageId;
    }

    List<Criterion> criteria() {
        return List.copyOf(criteria);
    }
}

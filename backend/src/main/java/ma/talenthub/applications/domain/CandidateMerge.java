package ma.talenthub.applications.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Une fusion de doublons, gardée pour pouvoir l'annuler. Sa date est celle de sa création. */
@Entity
@Table(name = "candidate_merge")
class CandidateMerge extends TenantOwnedEntity {

    private UUID keptId;
    private UUID absorbedId;
    private UUID mergedBy;

    /** Candidature fermée par la fusion vers la candidature gardée à sa place. */
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<UUID, UUID> closedApplications = new LinkedHashMap<>();

    private UUID undoneBy;
    private Instant undoneAt;

    protected CandidateMerge() {
    }

    CandidateMerge(UUID keptId, UUID absorbedId, UUID mergedBy) {
        this.keptId = keptId;
        this.absorbedId = absorbedId;
        this.mergedBy = mergedBy;
    }

    void closed(Map<UUID, UUID> applications) {
        closedApplications.putAll(applications);
    }

    void undo(UUID user, Instant now) {
        this.undoneBy = user;
        this.undoneAt = now;
    }

    UUID keptId() {
        return keptId;
    }

    UUID absorbedId() {
        return absorbedId;
    }

    UUID mergedBy() {
        return mergedBy;
    }

    Map<UUID, UUID> closedApplications() {
        return Map.copyOf(closedApplications);
    }

    boolean undone() {
        return undoneAt != null;
    }

    boolean involves(UUID candidateId) {
        return keptId.equals(candidateId) || absorbedId.equals(candidateId);
    }
}

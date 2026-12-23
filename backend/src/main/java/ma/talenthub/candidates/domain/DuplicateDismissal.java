package ma.talenthub.candidates.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Deux profils confirmés comme étant des personnes différentes. */
@Entity
@Table(name = "duplicate_dismissal")
class DuplicateDismissal extends TenantOwnedEntity {

    private UUID firstCandidateId;
    private UUID secondCandidateId;
    private UUID dismissedBy;

    protected DuplicateDismissal() {
    }

    DuplicateDismissal(UUID one, UUID other, UUID dismissedBy) {
        // Ordre des octets, celui de PostgreSQL (LEAST et GREATEST).
        boolean ordered = one.toString().compareTo(other.toString()) < 0;
        this.firstCandidateId = ordered ? one : other;
        this.secondCandidateId = ordered ? other : one;
        this.dismissedBy = dismissedBy;
    }

    UUID first() {
        return firstCandidateId;
    }

    UUID second() {
        return secondCandidateId;
    }
}

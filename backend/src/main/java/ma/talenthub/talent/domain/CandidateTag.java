package ma.talenthub.talent.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "candidate_tag")
class CandidateTag extends TenantOwnedEntity {

    private UUID candidateId;
    private String label;

    protected CandidateTag() {
    }

    CandidateTag(UUID candidateId, String label) {
        this.candidateId = candidateId;
        this.label = label;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    UUID candidateId() {
        return candidateId;
    }

    String label() {
        return label;
    }
}

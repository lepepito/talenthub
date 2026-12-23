package ma.talenthub.talent.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "talent_pool_member")
class TalentPoolMember extends TenantOwnedEntity {

    private UUID poolId;
    private UUID candidateId;
    private UUID addedBy;

    protected TalentPoolMember() {
    }

    TalentPoolMember(UUID poolId, UUID candidateId, UUID addedBy) {
        this.poolId = poolId;
        this.candidateId = candidateId;
        this.addedBy = addedBy;
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    UUID poolId() {
        return poolId;
    }

    UUID candidateId() {
        return candidateId;
    }

    UUID addedBy() {
        return addedBy;
    }
}

package ma.talenthub.talent.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
@Table(name = "talent_pool")
class TalentPool extends TenantOwnedEntity {

    private String name;
    private String description;
    private UUID createdBy;

    protected TalentPool() {
    }

    TalentPool(String name, String description, UUID createdBy) {
        this.name = name;
        this.description = description;
        this.createdBy = createdBy;
    }

    void describe(String newName, String newDescription) {
        this.name = newName;
        this.description = newDescription;
    }

    String name() {
        return name;
    }

    String description() {
        return description;
    }
}

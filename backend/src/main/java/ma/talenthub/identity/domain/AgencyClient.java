package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Entreprise pour laquelle le cabinet recrute, avec ou sans compte TalentHub. */
@Entity
@Table(name = "agency_client")
public class AgencyClient extends TenantOwnedEntity {

    private String name;

    protected AgencyClient() {
    }

    AgencyClient(String name) {
        this.name = name;
    }

    void rename(String newName) {
        this.name = newName;
    }

    public String getName() {
        return name;
    }
}

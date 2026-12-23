package ma.talenthub.compliance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.UUID;
import ma.talenthub.compliance.AgeRange;
import ma.talenthub.compliance.Gender;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

@Entity
public class SelfDeclaration extends TenantOwnedEntity {

    private UUID applicationId;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    @Enumerated(EnumType.STRING)
    private AgeRange ageRange;

    protected SelfDeclaration() {
    }

    SelfDeclaration(UUID applicationId, Gender gender, AgeRange ageRange) {
        this.applicationId = applicationId;
        this.gender = gender;
        this.ageRange = ageRange;
    }

    Gender gender() {
        return gender;
    }

    AgeRange ageRange() {
        return ageRange;
    }
}

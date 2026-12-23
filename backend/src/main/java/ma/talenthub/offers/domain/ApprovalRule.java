package ma.talenthub.offers.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Une étape du circuit de validation de l'entreprise : son nom et la personne qui décide. */
@Entity
@Table(name = "offer_approval_rule")
public class ApprovalRule extends TenantOwnedEntity {

    private int position;
    private String name;
    private UUID approverId;

    protected ApprovalRule() {
    }

    ApprovalRule(int position, String name, UUID approverId) {
        this.position = position;
        this.name = name;
        this.approverId = approverId;
    }

    String getName() {
        return name;
    }

    UUID getApproverId() {
        return approverId;
    }
}

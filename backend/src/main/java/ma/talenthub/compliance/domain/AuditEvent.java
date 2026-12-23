package ma.talenthub.compliance.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Une ligne du journal d'audit. En ajout seul : le compte applicatif n'a pas le droit de la
 * modifier ni de la supprimer (voir la migration V1). {@code @Immutable} évite qu'Hibernate tente une
 * mise à jour quand un détail relu du JSON n'a plus le même type Java (un montant, par exemple).
 */
@Entity
@Immutable
@Table(name = "audit_event")
public class AuditEvent extends TenantOwnedEntity {

    private UUID actorId;
    private String actorType;
    private String action;
    private String entityType;
    private UUID entityId;
    private String ip;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> details = new LinkedHashMap<>();

    protected AuditEvent() {
    }

    AuditEvent(UUID actorId, String actorType, String action, String entityType, UUID entityId, String ip,
            Map<String, Object> details) {
        this.actorId = actorId;
        this.actorType = actorType;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.ip = ip;
        this.details = new LinkedHashMap<>(details);
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getActorType() {
        return actorType;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getIp() {
        return ip;
    }

    public Map<String, Object> getDetails() {
        return details;
    }
}

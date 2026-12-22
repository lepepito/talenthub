package ma.talenthub.shared.audit;

import java.util.Map;
import java.util.UUID;

/**
 * Journal d'audit (exigence E3), écrit dans la transaction de l'action journalisée.
 * Les détails contiennent des identifiants et des valeurs techniques, jamais de données personnelles.
 */
public interface AuditTrail {

    void record(String action, String entityType, UUID entityId, Map<String, Object> details);

    /** Quand l'auteur n'est pas encore « connecté » au sens HTTP : inscription, connexion. */
    void recordAs(UUID actorId, String action, String entityType, UUID entityId);

    default void record(String action, String entityType, UUID entityId) {
        record(action, entityType, entityId, Map.of());
    }
}

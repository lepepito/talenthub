package ma.talenthub.compliance.domain;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Component
class JpaAuditTrail implements AuditTrail {

    private final AuditEventRepository events;

    JpaAuditTrail(AuditEventRepository events) {
        this.events = events;
    }

    @Override
    @Transactional
    public void record(String action, String entityType, UUID entityId, Map<String, Object> details) {
        UUID actor = CurrentUser.fromContext().map(CurrentUser::userId).orElse(null);
        save(actor, action, entityType, entityId, details);
    }

    @Override
    @Transactional
    public void recordAs(UUID actorId, String action, String entityType, UUID entityId) {
        save(actorId, action, entityType, entityId, Map.of());
    }

    private void save(UUID actorId, String action, String entityType, UUID entityId, Map<String, Object> details) {
        HttpServletRequest request = currentRequest();
        String actorType = actorId != null ? actorType() : request != null ? "ANONYMOUS" : "SYSTEM";
        // L'adresse réseau d'un candidat (anonyme) n'est pas gardée : le journal ne s'efface pas. Elle
        // l'est pour les connexions, où elle sert à repérer une intrusion.
        boolean keepAddress = request != null && (actorId != null || action.startsWith("auth."));
        events.save(new AuditEvent(actorId, actorType, action, entityType, entityId,
                keepAddress ? request.getRemoteAddr() : null, details));
    }

    /** « SUPPORT » quand l'auteur vient de l'éditeur : accès de support, ou décision de la console. */
    private static String actorType() {
        boolean support = CurrentUser.fromContext()
                .map(user -> user.support()
                        || TenantContext.current().map(tenant -> !tenant.equals(user.tenantId())).orElse(false))
                .orElse(false);
        return support ? "SUPPORT" : "USER";
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}

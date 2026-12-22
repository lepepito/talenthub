package ma.talenthub.compliance.domain;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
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
        String actorType = actorId != null ? "USER" : request != null ? "ANONYMOUS" : "SYSTEM";
        events.save(new AuditEvent(actorId, actorType, action, entityType, entityId,
                request != null ? request.getRemoteAddr() : null, details));
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}

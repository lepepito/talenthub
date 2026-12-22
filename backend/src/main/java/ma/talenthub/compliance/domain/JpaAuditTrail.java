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
        var user = CurrentUser.fromContext();
        HttpServletRequest request = currentRequest();
        String actorType = user.isPresent() ? "USER" : request != null ? "ANONYMOUS" : "SYSTEM";
        events.save(new AuditEvent(user.map(CurrentUser::userId).orElse(null), actorType, action, entityType,
                entityId, request != null ? request.getRemoteAddr() : null, details));
    }

    private static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest()
                : null;
    }
}

package ma.talenthub.compliance.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import ma.talenthub.compliance.domain.AuditEvent;
import ma.talenthub.compliance.domain.AuditEventRepository;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.web.PageResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Journal d'audit")
class AuditController {

    record AuditEventResponse(UUID id, Instant at, String action, String entityType, UUID entityId, String actorType,
            UUID actorId, String actorName, String ip, Map<String, Object> details) {
    }

    private final AuditEventRepository events;
    private final UserDirectory users;

    AuditController(AuditEventRepository events, UserDirectory users) {
        this.events = events;
        this.users = users;
    }

    /** Journal de la console : les décisions de l'éditeur, dans son propre espace. */
    @GetMapping("/platform/audit-events")
    @PreAuthorize("hasRole('SERVICE_ADMIN')")
    PageResponse<AuditEventResponse> platform(@RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        return list(action, null, null, page, size);
    }

    @GetMapping("/audit-events")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    PageResponse<AuditEventResponse> list(@RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType, @RequestParam(required = false) UUID entityId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        Page<AuditEvent> result = events.search(action, entityType, entityId,
                PageResponse.request(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        List<UUID> actorIds = result.stream().map(AuditEvent::getActorId).filter(Objects::nonNull).distinct().toList();
        Map<UUID, UserView> actors = users.byIds(actorIds);
        return PageResponse.of(result, e -> new AuditEventResponse(e.getId(), e.getCreatedAt(), e.getAction(),
                e.getEntityType(), e.getEntityId(), e.getActorType(), e.getActorId(),
                e.getActorId() != null && actors.containsKey(e.getActorId()) ? actors.get(e.getActorId()).fullName() : null,
                e.getIp(), e.getDetails()));
    }
}

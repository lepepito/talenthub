package ma.talenthub.shared.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Utilisateur connecté, lu depuis le jeton d'accès.
 *
 * @param support accès de support de l'éditeur dans l'espace d'une entreprise : lecture seule
 */
public record CurrentUser(UUID userId, UUID tenantId, Role role, String name, boolean support) {

    public static final String TENANT_CLAIM = "tid";
    public static final String ROLE_CLAIM = "role";
    public static final String NAME_CLAIM = "name";
    public static final String SUPPORT_CLAIM = "support";

    public CurrentUser(UUID userId, UUID tenantId, Role role, String name) {
        this(userId, tenantId, role, name, false);
    }

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(UUID.fromString(jwt.getSubject()), UUID.fromString(jwt.getClaimAsString(TENANT_CLAIM)),
                Role.valueOf(jwt.getClaimAsString(ROLE_CLAIM)), jwt.getClaimAsString(NAME_CLAIM),
                Boolean.TRUE.equals(jwt.getClaimAsBoolean(SUPPORT_CLAIM)));
    }

    public static Optional<CurrentUser> fromContext() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt
                && jwt.getClaimAsString(TENANT_CLAIM) != null) {
            return Optional.of(from(jwt));
        }
        return Optional.empty();
    }
}

package ma.talenthub.identity;

import java.time.Instant;
import java.util.UUID;
import ma.talenthub.shared.security.Role;

public record UserView(UUID id, String email, String fullName, Role role, boolean active, String locale,
        Instant createdAt, Instant lastLoginAt) {
}

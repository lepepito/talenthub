package ma.talenthub.identity.domain;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestion de l'équipe par l'administrateur de l'entreprise. */
@Service
@Transactional
public class UserService implements UserDirectory {

    public record CreateUser(String email, String fullName, Role role, String password, String locale) {
    }

    public record UpdateUser(Role role, Boolean active) {
    }

    private final UserAccountRepository users;
    private final LoginIdentityRepository identities;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuditTrail audit;
    private final Quotas quotas;
    private final Clock clock;

    UserService(UserAccountRepository users, LoginIdentityRepository identities, RefreshTokenRepository refreshTokens,
            PasswordEncoder passwordEncoder, AuditTrail audit, Quotas quotas, Clock clock) {
        this.users = users;
        this.identities = identities;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.quotas = quotas;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<UserView> list() {
        return users.findAllByOrderByFullNameAsc().stream().map(UserAccount::toView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserView> activeUsers() {
        return users.findByActiveTrueOrderByFullNameAsc().stream().map(UserAccount::toView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UserView> byIds(Collection<UUID> ids) {
        return users.findAllById(ids).stream()
                .map(UserAccount::toView)
                .collect(Collectors.toMap(UserView::id, Function.identity()));
    }

    public UserView create(CreateUser command) {
        requireAssignable(command.role());
        Passwords.validate(command.password());
        String email = Emails.normalize(command.email());
        if (identities.existsById(email)) {
            throw ApiException.conflict("auth.email_taken", "Un compte existe déjà avec cette adresse e-mail");
        }
        quotas.requireRoom(Metric.USERS);
        UserAccount user = users.save(new UserAccount(email, passwordEncoder.encode(command.password()),
                command.fullName().strip(), command.role(), command.locale()));
        identities.save(new LoginIdentity(email, user.getId(), TenantContext.require()));
        audit.record("user.created", "user", user.getId(), Map.of("role", command.role().name()));
        return user.toView();
    }

    public UserView update(UUID id, UpdateUser command, CurrentUser actor) {
        UserAccount user = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("user.not_found", "Utilisateur introuvable"));
        boolean roleChange = command.role() != null && command.role() != user.getRole();
        boolean activeChange = command.active() != null && command.active() != user.isActive();
        if (!roleChange && !activeChange) {
            return user.toView();
        }
        if (user.getId().equals(actor.userId())) {
            throw ApiException.conflict("user.self_change", "Vous ne pouvez pas modifier votre propre rôle");
        }
        boolean losesAdmin = user.getRole() == Role.COMPANY_ADMIN
                && (roleChange || (activeChange && !command.active()));
        if (losesAdmin && users.countByRoleAndActiveTrue(Role.COMPANY_ADMIN) <= 1) {
            throw ApiException.conflict("user.last_admin", "L'entreprise doit garder au moins un administrateur");
        }
        if (roleChange) {
            requireAssignable(command.role());
            audit.record("user.role_changed", "user", id,
                    Map.of("from", user.getRole().name(), "to", command.role().name()));
            user.changeRole(command.role());
        }
        if (activeChange) {
            if (command.active()) {
                quotas.requireRoom(Metric.USERS);
            }
            user.setActive(command.active());
            audit.record(command.active() ? "user.reactivated" : "user.deactivated", "user", id);
        }
        // Un changement de droits prend effet tout de suite : les sessions sont fermées.
        refreshTokens.revokeUser(id, clock.instant());
        return user.toView();
    }

    private static void requireAssignable(Role role) {
        if (role == Role.SERVICE_ADMIN) {
            throw ApiException.forbidden("user.role_forbidden", "Ce rôle est réservé à l'éditeur du service");
        }
    }
}

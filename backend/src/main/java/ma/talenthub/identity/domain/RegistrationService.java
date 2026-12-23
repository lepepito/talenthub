package ma.talenthub.identity.domain;

import java.time.Clock;
import java.time.Duration;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.identity.CompanyRegistered;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.Slugs;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.ratelimit.RateLimitProperties;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/** Inscription d'une entreprise : l'entreprise et son premier administrateur, en une transaction. */
@Service
public class RegistrationService {

    private static final Set<String> RESERVED_SLUGS = Set.of("api", "admin", "app", "www", "platform", "carrieres",
            "careers", "jobs", "suivi", "mes-donnees", "logo", "offres", "lire-cv", "portal", "signature", "test",
            "espace");

    public record RegisterCommand(String companyName, CompanyType companyType, String fullName, String email,
            String password, String locale, String timezone) {
    }

    private final CompanyRepository companies;
    private final UserAccountRepository users;
    private final LoginIdentityRepository identities;
    private final PasswordEncoder passwordEncoder;
    private final AuthService auth;
    private final TenantScope tenants;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties limits;
    private final ApplicationEventPublisher events;
    private final AuditTrail audit;
    private final Clock clock;

    RegistrationService(CompanyRepository companies, UserAccountRepository users, LoginIdentityRepository identities,
            PasswordEncoder passwordEncoder, AuthService auth, TenantScope tenants, RateLimiter rateLimiter,
            RateLimitProperties limits, ApplicationEventPublisher events, AuditTrail audit, Clock clock) {
        this.companies = companies;
        this.users = users;
        this.identities = identities;
        this.passwordEncoder = passwordEncoder;
        this.auth = auth;
        this.tenants = tenants;
        this.rateLimiter = rateLimiter;
        this.limits = limits;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public AuthService.Session register(RegisterCommand command, String clientIp) {
        rateLimiter.require("register:ip:" + clientIp, limits.registrationsPerIpPerHour(), Duration.ofHours(1));
        if (command.companyType() == CompanyType.PLATFORM) {
            throw ApiException.badRequest("company.invalid_type", "Type d'entreprise non autorisé");
        }
        Passwords.validate(command.password());
        String email = Emails.normalize(command.email());
        if (identities.existsById(email)) {
            throw ApiException.conflict("auth.email_taken", "Un compte existe déjà avec cette adresse e-mail");
        }
        UUID companyId = Ids.next();
        return tenants.execute(companyId, () -> {
            String name = command.companyName().strip();
            Company company = companies.save(new Company(companyId, name, uniqueSlug(name), command.companyType(),
                    command.locale(), command.timezone(), clock.instant()));
            UserAccount admin = users.save(new UserAccount(email, passwordEncoder.encode(command.password()),
                    command.fullName().strip(), Role.COMPANY_ADMIN, command.locale()));
            identities.save(new LoginIdentity(email, admin.getId(), companyId));
            admin.recordLogin(clock.instant());
            audit.recordAs(admin.getId(), "company.registered", "company", company.getId());
            events.publishEvent(new CompanyRegistered(companyId, command.locale()));
            return auth.openSession(admin, companyId);
        });
    }

    private String uniqueSlug(String name) {
        String base = Slugs.slugify(name, "entreprise");
        String slug = base;
        for (int i = 2; RESERVED_SLUGS.contains(slug) || companies.existsBySlug(slug); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }
}

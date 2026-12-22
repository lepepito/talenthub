package ma.talenthub.identity.domain;

import java.time.Clock;
import java.util.UUID;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Crée au démarrage le compte « administrateur du service » si l'adresse et le mot de passe sont
 * fournis par variables d'environnement (aucun mot de passe n'est écrit dans le code).
 */
@Component
@Profile("api")
class PlatformBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformBootstrap.class);

    private final CompanyRepository companies;
    private final UserAccountRepository users;
    private final LoginIdentityRepository identities;
    private final PasswordEncoder passwordEncoder;
    private final TenantScope tenants;
    private final Clock clock;
    private final String email;
    private final String password;

    PlatformBootstrap(CompanyRepository companies, UserAccountRepository users, LoginIdentityRepository identities,
            PasswordEncoder passwordEncoder, TenantScope tenants, Clock clock,
            @Value("${talenthub.platform-admin.email:}") String email,
            @Value("${talenthub.platform-admin.password:}") String password) {
        this.companies = companies;
        this.users = users;
        this.identities = identities;
        this.passwordEncoder = passwordEncoder;
        this.tenants = tenants;
        this.clock = clock;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        String normalized = Emails.normalize(email);
        if (identities.existsById(normalized)) {
            return;
        }
        Passwords.validate(password);
        UUID companyId = companies.findFirstByType(CompanyType.PLATFORM).map(Company::getId).orElseGet(Ids::next);
        tenants.run(companyId, () -> {
            if (!companies.existsById(companyId)) {
                companies.save(new Company(companyId, "TalentHub", "platform", CompanyType.PLATFORM, "fr",
                        "Africa/Casablanca", clock.instant()));
            }
            UserAccount admin = users.save(new UserAccount(normalized, passwordEncoder.encode(password),
                    "Administrateur du service", Role.SERVICE_ADMIN, "fr"));
            identities.save(new LoginIdentity(normalized, admin.getId(), companyId));
            log.info("Compte administrateur du service créé");
        });
    }
}

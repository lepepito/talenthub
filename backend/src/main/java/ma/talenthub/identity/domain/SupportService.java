package ma.talenthub.identity.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.SupportAccessOpened;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * « Support avec accès tracé » : l'éditeur consulte l'espace d'une entreprise en lecture seule,
 * pendant trente minutes, avec un motif. L'ouverture est journalisée des deux côtés et signalée aux
 * administrateurs de l'entreprise ; chaque page consultée l'est aussi.
 */
@Service
public class SupportService {

    static final Duration DURATION = Duration.ofMinutes(30);
    private static final String NAME = "Support TalentHub";

    public record SupportSession(String accessToken, long expiresInSeconds, UserView user, CompanyView company) {
    }

    private final CompanyService companies;
    private final UserAccountRepository users;
    private final TokenService tokens;
    private final TenantScope tenants;
    private final AuditTrail audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    SupportService(CompanyService companies, UserAccountRepository users, TokenService tokens, TenantScope tenants,
            AuditTrail audit, ApplicationEventPublisher events, Clock clock) {
        this.companies = companies;
        this.users = users;
        this.tokens = tokens;
        this.tenants = tenants;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    public SupportSession open(UUID companyId, String reason, CurrentUser admin) {
        CompanyView company = companies.get(companyId);
        if (company.type() == CompanyType.PLATFORM) {
            throw ApiException.notFound("company.not_found", "Entreprise introuvable");
        }
        UserAccount account = users.findById(admin.userId()).orElseThrow();
        Instant now = clock.instant();
        Instant until = now.plus(DURATION);
        tenants.run(companyId, () -> {
            audit.record("support.session_opened", "company", companyId,
                    Map.of("reason", reason, "until", until.toString()));
            events.publishEvent(new SupportAccessOpened(companyId, reason, until));
        });
        audit.record("support.session_opened", "company", companyId, Map.of("reason", reason));
        UserView user = new UserView(account.getId(), account.toView().email(), NAME, Role.COMPANY_ADMIN, true,
                account.toView().locale(), account.toView().createdAt(), account.toView().lastLoginAt());
        return new SupportSession(tokens.supportToken(account.getId(), companyId, NAME, until), DURATION.toSeconds(),
                user, company);
    }
}

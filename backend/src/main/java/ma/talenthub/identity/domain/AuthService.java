package ma.talenthub.identity.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.ratelimit.RateLimitProperties;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    public record Session(String accessToken, long expiresInSeconds, String refreshToken, Instant refreshExpiresAt,
            UserView user, CompanyView company) {
    }

    private record Opened(Session session, UUID refreshTokenId) {
    }

    private final LoginIdentityRepository identities;
    private final UserAccountRepository users;
    private final CompanyRepository companies;
    private final RefreshTokenRepository refreshTokens;
    private final TokenService tokens;
    private final PasswordEncoder passwordEncoder;
    private final SecurityProperties properties;
    private final RateLimiter rateLimiter;
    private final RateLimitProperties limits;
    private final TenantScope tenants;
    private final AuditTrail audit;
    private final Clock clock;
    /** Sert à comparer un mot de passe même quand l'adresse n'existe pas (temps de réponse identique). */
    private final String dummyHash;

    AuthService(LoginIdentityRepository identities, UserAccountRepository users, CompanyRepository companies,
            RefreshTokenRepository refreshTokens, TokenService tokens, PasswordEncoder passwordEncoder,
            SecurityProperties properties, RateLimiter rateLimiter, RateLimitProperties limits, TenantScope tenants,
            AuditTrail audit, Clock clock) {
        this.identities = identities;
        this.users = users;
        this.companies = companies;
        this.refreshTokens = refreshTokens;
        this.tokens = tokens;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.limits = limits;
        this.tenants = tenants;
        this.audit = audit;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(Ids.next().toString());
    }

    public Session login(String email, String password, String clientIp) {
        String normalized = Emails.normalize(email);
        rateLimiter.require("login:ip:" + clientIp, limits.loginPerIpPerMinute(), Duration.ofMinutes(1));
        rateLimiter.require("login:email:" + normalized, limits.loginPerEmailPerMinute(), Duration.ofMinutes(1));

        LoginIdentity identity = identities.findById(normalized).orElse(null);
        if (identity == null) {
            Passwords.matches(passwordEncoder, password, dummyHash);
            throw invalidCredentials();
        }
        return tenants.execute(identity.getTenantId(), () -> authenticate(identity, password))
                .orElseThrow(AuthService::invalidCredentials);
    }

    private Optional<Session> authenticate(LoginIdentity identity, String password) {
        UserAccount user = users.findById(identity.getUserId()).orElse(null);
        if (user == null || !Passwords.matches(passwordEncoder, password, user.getPasswordHash()) || !user.isActive()) {
            audit.record("auth.login_failed", "user", identity.getUserId());
            return Optional.empty();
        }
        user.recordLogin(clock.instant());
        audit.recordAs(user.getId(), "auth.login", "user", user.getId());
        return Optional.of(open(user, identity.getTenantId(), Ids.next()).session());
    }

    /** Échange un jeton de rafraîchissement contre une nouvelle session (rotation). */
    public Session refresh(String rawToken) {
        String hash = TokenService.hash(rawToken);
        UUID tenantId = refreshTokens.findTenantIdByTokenHash(hash).orElseThrow(AuthService::sessionExpired);
        return tenants.execute(tenantId, () -> rotate(hash, tenantId)).orElseThrow(AuthService::sessionExpired);
    }

    private Optional<Session> rotate(String hash, UUID tenantId) {
        RefreshToken token = refreshTokens.findByTokenHash(hash).orElse(null);
        Instant now = clock.instant();
        if (token == null || token.getExpiresAt().isBefore(now)) {
            return Optional.empty();
        }
        if (token.getRevokedAt() != null) {
            boolean concurrentRefresh = token.getReplacedBy() != null
                    // Deux onglets qui rafraîchissent en même temps ne sont pas un vol de jeton.
                    && token.getRevokedAt().isAfter(now.minus(properties.refreshReuseGrace()))
                    && refreshTokens.existsByFamilyIdAndRevokedAtIsNull(token.getFamilyId());
            if (!concurrentRefresh) {
                // Un jeton déjà utilisé revient : il a pu être volé, on ferme toute la famille.
                refreshTokens.revokeFamily(token.getFamilyId(), now);
                audit.record("auth.refresh_reused", "user", token.getUserId());
                return Optional.empty();
            }
        }
        UserAccount user = users.findById(token.getUserId()).filter(UserAccount::isActive).orElse(null);
        if (user == null) {
            refreshTokens.revokeFamily(token.getFamilyId(), now);
            return Optional.empty();
        }
        Opened opened = open(user, tenantId, token.getFamilyId());
        if (token.getRevokedAt() == null) {
            token.rotate(now, opened.refreshTokenId());
        }
        return Optional.of(opened.session());
    }

    public void logout(String rawToken) {
        String hash = TokenService.hash(rawToken);
        refreshTokens.findTenantIdByTokenHash(hash).ifPresent(tenantId -> tenants.run(tenantId,
                () -> refreshTokens.findByTokenHash(hash).ifPresent(token -> {
                    refreshTokens.revokeFamily(token.getFamilyId(), clock.instant());
                    audit.recordAs(token.getUserId(), "auth.logout", "user", token.getUserId());
                })));
    }

    Session openSession(UserAccount user, UUID tenantId) {
        return open(user, tenantId, Ids.next()).session();
    }

    private Opened open(UserAccount user, UUID tenantId, UUID familyId) {
        Instant now = clock.instant();
        Instant refreshExpiry = now.plus(properties.refreshTokenTtl());
        String rawRefresh = tokens.newRefreshToken();
        RefreshToken stored = refreshTokens.save(new RefreshToken(familyId, user.getId(), tenantId,
                TokenService.hash(rawRefresh), now, refreshExpiry));
        CompanyView company = companies.findById(tenantId).orElseThrow().toView();
        Session session = new Session(tokens.accessToken(user, tenantId), properties.accessTokenTtl().toSeconds(),
                rawRefresh, refreshExpiry, user.toView(), company);
        return new Opened(session, stored.getId());
    }

    private static ApiException invalidCredentials() {
        return ApiException.unauthorized("auth.invalid_credentials", "Adresse e-mail ou mot de passe incorrect");
    }

    private static ApiException sessionExpired() {
        return ApiException.unauthorized("auth.session_expired", "Session expirée, reconnectez-vous");
    }
}

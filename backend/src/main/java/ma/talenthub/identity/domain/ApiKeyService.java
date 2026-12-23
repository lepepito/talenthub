package ma.talenthub.identity.domain;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ma.talenthub.identity.IntegrationClient;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Clés d'API des partenaires : création, révocation, vérification. */
@Service
@Transactional
public class ApiKeyService {

    /** « th_ », l'entreprise en hexadécimal, « _ », puis 256 bits de secret. */
    private static final Pattern FORMAT = Pattern.compile("th_([0-9a-f]{32})_[A-Za-z0-9_-]{43}");

    private static final int MAX_ACTIVE = 20;

    public record KeyView(UUID id, String name, String channel, String hint, Instant createdAt, Instant lastUsedAt,
            Instant revokedAt) {
    }

    /** La clé complète n'est rendue qu'une fois, à la création. */
    public record CreatedKey(KeyView key, String secret) {
    }

    private final ApiKeyRepository keys;
    private final AuditTrail audit;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    ApiKeyService(ApiKeyRepository keys, AuditTrail audit, Clock clock) {
        this.keys = keys;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<KeyView> list() {
        return keys.findAllByOrderByCreatedAtDesc().stream().map(ApiKeyService::view).toList();
    }

    public CreatedKey create(String name, String channel, CurrentUser user) {
        if (keys.countByRevokedAtIsNull() >= MAX_ACTIVE) {
            throw ApiException.conflict("integration.too_many_keys",
                    "Révoquez une clé avant d'en créer une nouvelle");
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = "th_" + HexFormat.of().formatHex(toBytes(TenantContext.require())) + "_"
                + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        ApiKey key = keys.saveAndFlush(new ApiKey(name.strip(), channel, secret.substring(secret.length() - 4),
                TokenService.hash(secret), user.userId()));
        audit.record("integration.key_created", "api_key", key.getId(), Map.of("channel", channel));
        return new CreatedKey(view(key), secret);
    }

    public void revoke(UUID id) {
        ApiKey key = keys.findById(id)
                .orElseThrow(() -> ApiException.notFound("integration.key_not_found", "Clé introuvable"));
        if (!key.revoked()) {
            key.revoke(clock.instant());
            audit.record("integration.key_revoked", "api_key", id);
        }
    }

    /** L'entreprise annoncée par la clé ; elle n'est crue qu'après vérification de l'empreinte. */
    public static Optional<UUID> tenantOf(String secret) {
        Matcher matcher = FORMAT.matcher(secret == null ? "" : secret);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        String hex = matcher.group(1);
        return Optional.of(new UUID(Long.parseUnsignedLong(hex, 0, 16, 16), Long.parseUnsignedLong(hex, 16, 32, 16)));
    }

    /** À appeler dans l'entreprise annoncée par la clé. */
    public Optional<IntegrationClient> authenticate(String secret) {
        return keys.findByKeyHash(TokenService.hash(secret))
                .filter(key -> !key.revoked())
                .map(key -> {
                    Instant now = clock.instant();
                    // Une écriture par minute au plus : la date sert à repérer une clé oubliée.
                    if (key.getLastUsedAt() == null || key.getLastUsedAt().isBefore(now.minusSeconds(60))) {
                        key.used(now);
                    }
                    return new IntegrationClient(key.getId(), key.getTenantId(), key.getName(), key.getChannel());
                });
    }

    private static byte[] toBytes(UUID id) {
        return java.nio.ByteBuffer.allocate(16)
                .putLong(id.getMostSignificantBits())
                .putLong(id.getLeastSignificantBits())
                .array();
    }

    private static KeyView view(ApiKey key) {
        return new KeyView(key.getId(), key.getName(), key.getChannel(), key.getHint(), key.getCreatedAt(),
                key.getLastUsedAt(), key.getRevokedAt());
    }
}

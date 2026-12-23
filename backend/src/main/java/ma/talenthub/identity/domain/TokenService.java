package ma.talenthub.identity.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Jetons d'accès (JWT signé, court) et jetons de rafraîchissement (aléatoires, à usage unique). */
@Component
class TokenService {

    private final JwtEncoder encoder;
    private final SecurityProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    TokenService(JwtEncoder encoder, SecurityProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    String accessToken(UserAccount user, UUID tenantId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityProperties.ISSUER)
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .subject(user.getId().toString())
                .id(Ids.next().toString())
                .claim(CurrentUser.TENANT_CLAIM, tenantId.toString())
                .claim(CurrentUser.ROLE_CLAIM, user.getRole().name())
                .claim(CurrentUser.NAME_CLAIM, user.getFullName())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** Jeton de support : lecture seule dans l'entreprise visée, sans rafraîchissement possible. */
    String supportToken(UUID adminId, UUID tenantId, String name, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityProperties.ISSUER)
                .issuedAt(clock.instant())
                .expiresAt(expiresAt)
                .subject(adminId.toString())
                .id(Ids.next().toString())
                .claim(CurrentUser.TENANT_CLAIM, tenantId.toString())
                .claim(CurrentUser.ROLE_CLAIM, Role.COMPANY_ADMIN.name())
                .claim(CurrentUser.NAME_CLAIM, name)
                .claim(CurrentUser.SUPPORT_CLAIM, true)
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

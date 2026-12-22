package ma.talenthub.identity.domain;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("talenthub.security")
public record SecurityProperties(String jwtSecret, Duration accessTokenTtl, Duration refreshTokenTtl,
        boolean secureCookies, List<String> allowedOrigins, int bcryptStrength, Duration refreshReuseGrace) {

    public static final String ISSUER = "https://talenthub.ma";

    public SecurityProperties {
        if (jwtSecret != null && !jwtSecret.isBlank() && jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("talenthub.security.jwt-secret doit faire au moins 32 octets");
        }
        allowedOrigins = allowedOrigins == null ? List.of() : allowedOrigins.stream().filter(o -> !o.isBlank()).toList();
        refreshReuseGrace = refreshReuseGrace == null ? Duration.ofSeconds(10) : refreshReuseGrace;
    }
}

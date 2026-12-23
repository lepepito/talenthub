package ma.talenthub.shared.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("talenthub.rate-limit")
public record RateLimitProperties(boolean enabled, int anonymousPerMinute, int userPerMinute,
        int loginPerIpPerMinute, int loginPerEmailPerMinute, int registrationsPerIpPerHour, int applicationsPerIpPerHour,
        int cvPreviewsPerIpPerHour) {
}

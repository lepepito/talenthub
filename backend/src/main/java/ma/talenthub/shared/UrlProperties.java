package ma.talenthub.shared;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Adresses publiques des applications web, pour les liens envoyés par e-mail. */
@ConfigurationProperties("talenthub.urls")
public record UrlProperties(String careers, String recruiter) {
}

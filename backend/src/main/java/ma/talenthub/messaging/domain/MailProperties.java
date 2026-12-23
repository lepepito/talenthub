package ma.talenthub.messaging.domain;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Adresse d'expédition, sur un domaine authentifié (SPF, DKIM, DMARC) en production. */
@ConfigurationProperties("talenthub.mail")
public record MailProperties(String from) {
}

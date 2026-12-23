package ma.talenthub.shared.crypto;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Clés secrètes (32 octets en base64). Vides : clés de développement, refusées en production. */
@ConfigurationProperties("talenthub.secrets")
public record SecretsProperties(String storageKey, String linkKey) {
}

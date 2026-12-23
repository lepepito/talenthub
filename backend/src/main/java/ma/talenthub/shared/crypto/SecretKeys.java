package ma.talenthub.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Charge les clés au démarrage. Sans configuration, une clé de développement fixe est dérivée
 * (les fichiers restent lisibles après un redémarrage) ; le profil « prod » refuse de démarrer.
 */
@Component
public class SecretKeys {

    private static final Logger log = LoggerFactory.getLogger(SecretKeys.class);

    private final byte[] storage;
    private final byte[] link;

    SecretKeys(SecretsProperties properties, Environment environment) {
        boolean production = environment.acceptsProfiles(Profiles.of("prod"));
        this.storage = load("STORAGE_KEY", properties.storageKey(), production);
        this.link = load("LINK_KEY", properties.linkKey(), production);
    }

    /** Chiffrement des fichiers au repos. */
    public byte[] storage() {
        return storage.clone();
    }

    /** Signature des liens (suivi de candidature, téléchargements). */
    public byte[] link() {
        return link.clone();
    }

    private static byte[] load(String name, String value, boolean production) {
        if (value == null || value.isBlank()) {
            if (production) {
                throw new IllegalStateException(name + " est obligatoire en production (32 octets en base64)");
            }
            log.warn("{} absente : clé de développement utilisée, à ne jamais garder en production", name);
            return sha256("talenthub-dev-" + name);
        }
        byte[] key = Base64.getDecoder().decode(value.strip());
        if (key.length != 32) {
            throw new IllegalStateException(name + " doit faire exactement 32 octets (en base64), reçu " + key.length);
        }
        return Arrays.copyOf(key, key.length);
    }

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

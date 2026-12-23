package ma.talenthub.shared.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Jetons signés (HMAC-SHA256) : « contenu.signature ». Le contenu est lisible mais infalsifiable ;
 * l'usage (« suivi », « fichier ») est inclus dans la signature pour qu'un jeton ne serve qu'à ça.
 */
@Component
public class SignedTokens {

    private static final int SIGNATURE_BYTES = 16;
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final SecretKeySpec key;

    SignedTokens(SecretKeys keys) {
        this.key = new SecretKeySpec(keys.link(), "HmacSHA256");
    }

    public String sign(String purpose, byte[] payload) {
        return ENCODER.encodeToString(payload) + "." + ENCODER.encodeToString(signature(purpose, payload));
    }

    public Optional<byte[]> verify(String purpose, String token) {
        if (token == null || token.length() > 1024) {
            return Optional.empty();
        }
        int dot = token.indexOf('.');
        if (dot <= 0) {
            return Optional.empty();
        }
        try {
            byte[] payload = DECODER.decode(token.substring(0, dot));
            byte[] signature = DECODER.decode(token.substring(dot + 1));
            return MessageDigest.isEqual(signature, signature(purpose, payload))
                    ? Optional.of(payload)
                    : Optional.empty();
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private byte[] signature(String purpose, byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update(purpose.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) 0);
            return Arrays.copyOf(mac.doFinal(payload), SIGNATURE_BYTES);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

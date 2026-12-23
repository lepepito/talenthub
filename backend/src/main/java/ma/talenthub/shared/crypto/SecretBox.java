package ma.talenthub.shared.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Chiffre les secrets confiés à la plateforme (mots de passe d'agenda) avant de les écrire en base.
 * Le contexte (à quelle ligne appartient le secret) est authentifié : recopié ailleurs, un secret ne
 * se déchiffre pas.
 */
@Component
public class SecretBox {

    private static final byte FORMAT = 1;
    private static final int IV_BYTES = 12;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    SecretBox(SecretKeys keys) {
        // Clé distincte de celle des fichiers, dérivée d'elle.
        this.key = new SecretKeySpec(hmac(keys.storage(), "talenthub:secrets"), "AES");
    }

    public byte[] seal(String secret, String context) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        byte[] plain = secret.getBytes(StandardCharsets.UTF_8);
        byte[] sealed = run(Cipher.ENCRYPT_MODE, iv, plain, 0, plain.length, context);
        return ByteBuffer.allocate(1 + IV_BYTES + sealed.length).put(FORMAT).put(iv).put(sealed).array();
    }

    public String open(byte[] box, String context) {
        if (box.length < 1 + IV_BYTES || box[0] != FORMAT) {
            throw new IllegalStateException("Secret chiffré illisible");
        }
        byte[] iv = new byte[IV_BYTES];
        System.arraycopy(box, 1, iv, 0, IV_BYTES);
        return new String(run(Cipher.DECRYPT_MODE, iv, box, 1 + IV_BYTES, box.length - 1 - IV_BYTES, context),
                StandardCharsets.UTF_8);
    }

    private byte[] run(int mode, byte[] iv, byte[] input, int offset, int length, String context) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input, offset, length);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Échec du chiffrement d'un secret", e);
        }
    }

    private static byte[] hmac(byte[] key, String label) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(label.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

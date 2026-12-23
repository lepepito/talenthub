package ma.talenthub.shared.storage;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chiffrement AES-256-GCM des fichiers. L'emplacement du fichier est authentifié (données
 * associées) : un fichier recopié à l'emplacement d'une autre entreprise ne se déchiffre pas.
 */
final class FileCipher {

    private static final byte FORMAT = 1;
    private static final int IV_BYTES = 12;

    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    FileCipher(byte[] key) {
        this.key = new SecretKeySpec(key, "AES");
    }

    byte[] encrypt(byte[] plain, String location) {
        byte[] iv = new byte[IV_BYTES];
        random.nextBytes(iv);
        byte[] sealed = run(Cipher.ENCRYPT_MODE, iv, plain, 0, plain.length, location);
        return ByteBuffer.allocate(1 + IV_BYTES + sealed.length).put(FORMAT).put(iv).put(sealed).array();
    }

    byte[] decrypt(byte[] data, String location) {
        if (data.length < 1 + IV_BYTES || data[0] != FORMAT) {
            throw new IllegalStateException("Fichier chiffré illisible : " + location);
        }
        byte[] iv = new byte[IV_BYTES];
        System.arraycopy(data, 1, iv, 0, IV_BYTES);
        return run(Cipher.DECRYPT_MODE, iv, data, 1 + IV_BYTES, data.length - 1 - IV_BYTES, location);
    }

    private byte[] run(int mode, byte[] iv, byte[] input, int offset, int length, String location) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, iv));
            cipher.updateAAD(location.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input, offset, length);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Échec du chiffrement de " + location, e);
        }
    }
}

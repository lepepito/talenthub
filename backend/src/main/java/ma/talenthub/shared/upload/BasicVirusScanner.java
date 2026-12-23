package ma.talenthub.shared.upload;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Contrôle minimal pour le développement, sans serveur antivirus : reconnaît le fichier de test
 * EICAR et refuse les programmes exécutables.
 */
class BasicVirusScanner implements VirusScanner {

    // Écrite en deux morceaux pour que l'antivirus du poste de développement ne bloque pas ce fichier source.
    private static final byte[] EICAR = ("X5O!P%@AP[4\\PZX54(P^)7CC)7}$" + "EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")
            .getBytes(StandardCharsets.US_ASCII);

    @Override
    public Optional<String> findThreat(byte[] content) {
        if (startsWith(content, 'M', 'Z') || startsWith(content, 0x7F, 'E', 'L', 'F')) {
            return Optional.of("programme exécutable");
        }
        return indexOf(content, EICAR) >= 0 ? Optional.of("Eicar-Test-Signature") : Optional.empty();
    }

    private static boolean startsWith(byte[] content, int... prefix) {
        if (content.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (content[i] != (byte) prefix[i]) {
                return false;
            }
        }
        return true;
    }

    static int indexOf(byte[] content, byte[] pattern) {
        outer: for (int i = 0; i <= content.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (content[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}

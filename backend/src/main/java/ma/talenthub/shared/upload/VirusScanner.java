package ma.talenthub.shared.upload;

import java.util.Optional;

/** Antivirus appliqué à tout fichier reçu, avant enregistrement (exigence de sécurité §8). */
public interface VirusScanner {

    /** Nom de la menace détectée, ou vide si le fichier est sain. */
    Optional<String> findThreat(byte[] content);
}

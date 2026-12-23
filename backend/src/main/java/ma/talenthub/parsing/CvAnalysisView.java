package ma.talenthub.parsing;

import java.time.Instant;
import java.util.UUID;

/**
 * Analyse d'un document.
 *
 * @param text   texte extrait, {@code null} tant que l'analyse n'a pas réussi
 * @param edited vrai si un recruteur a corrigé le profil extrait
 */
public record CvAnalysisView(UUID documentId, Status status, Method method, String language, String text,
        CvProfile profile, boolean edited, String error, int parserVersion, Instant analyzedAt) {

    public enum Status {
        PENDING, DONE, FAILED
    }

    public enum Method {
        /** Texte contenu dans le fichier. */
        TEXT,
        /** Reconnaissance optique d'une image ou d'un document scanné. */
        OCR,
        /** Saisie par un recruteur, faute d'analyse possible. */
        MANUAL
    }
}

package ma.talenthub.compliance;

import java.util.UUID;
import ma.talenthub.shared.privacy.Erasure;

/** Exercice de ses droits par un candidat (E2), pour le portail candidat. */
public interface DataRights {

    enum Request {
        /** Recevoir une copie de ses données. */
        EXPORT,
        /** Les faire effacer. */
        ERASURE
    }

    /**
     * Envoie à l'adresse du candidat le lien qui permet de récupérer ou d'effacer ses données :
     * détenir le lien de suivi d'une candidature ne suffit pas, il faut aussi la boîte e-mail.
     */
    void sendLink(UUID candidateId, Request request, String locale);

    /** Efface la personne partout, dans une transaction à part. */
    void erase(UUID candidateId, Erasure reason);
}

package ma.talenthub.messaging;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Envoi et historique des messages aux candidats, pour les autres modules. */
public interface Messaging {

    /** Modèles fournis avec la plateforme ; chaque entreprise peut les réécrire. */
    String APPLICATION_RECEIVED = "application-received";
    String APPLICATION_DUPLICATE = "application-duplicate";
    String STAGE_ADVANCED = "stage-advanced";
    String APPLICATION_REJECTED = "application-rejected";
    String APPLICATION_WITHDRAWN = "application-withdrawn";

    /**
     * Destinataire et valeurs des variables d'un message.
     *
     * @param variables clés parmi {@code candidate.firstName}, {@code candidate.lastName}, {@code offer.title},
     *                  {@code stage.name}, {@code trackingUrl} ; l'entreprise et l'expéditeur sont ajoutés
     */
    record Envelope(String email, String name, String locale, UUID applicationId, UUID candidateId,
            Map<String, String> variables, UUID sentBy) {
    }

    /** Met en file un message construit à partir d'un modèle ; il est envoyé par le worker. */
    UUID sendTemplate(String templateKey, Envelope envelope);

    /** Met en file un message rédigé par le recruteur (les variables restent disponibles). */
    UUID send(String subject, String body, Envelope envelope);

    List<MessageView> history(UUID applicationId);

    /** Fusion de profils : l'historique suit le profil conservé. */
    void reassign(UUID fromCandidateId, UUID toCandidateId);

    /** Modèle fourni, ou modèle personnalisé de l'entreprise. */
    boolean templateExists(String templateKey);
}

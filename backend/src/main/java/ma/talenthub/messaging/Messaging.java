package ma.talenthub.messaging;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Envoi et historique des messages aux candidats, pour les autres modules. */
public interface Messaging {

    /** Modèles fournis avec la plateforme ; chaque entreprise peut les réécrire. */
    String APPLICATION_RECEIVED = "application-received";
    String APPLICATION_DUPLICATE = "application-duplicate";
    String STAGE_ADVANCED = "stage-advanced";
    String APPLICATION_REJECTED = "application-rejected";
    String APPLICATION_WITHDRAWN = "application-withdrawn";
    String INTERVIEW_PROPOSED = "interview-proposed";
    String INTERVIEW_CONFIRMED = "interview-confirmed";
    String INTERVIEW_REMINDER = "interview-reminder";
    String INTERVIEW_CANCELLED = "interview-cancelled";

    /** Liens « mes données » : fournis par la plateforme, pour que le lien ne disparaisse jamais. */
    String DATA_EXPORT = "data-export";
    String DATA_ERASURE = "data-erasure";

    /** Messages à l'équipe : fournis par la plateforme, non listés dans les modèles modifiables. */
    String STAFF_INTERVIEW_CONFIRMED = "staff-interview-confirmed";
    String STAFF_INTERVIEW_CANCELLED = "staff-interview-cancelled";
    String STAFF_INTERVIEW_ATTENTION = "staff-interview-attention";
    /** Entretien annulé à l'effacement des données d'un candidat, qui n'est pas nommé. */
    String STAFF_INTERVIEW_ERASED = "staff-interview-erased";
    String STAFF_CALENDAR_CLEANUP = "staff-calendar-cleanup";
    /** Demande d'avis sur une candidature à une étape. */
    String STAFF_EVALUATION_REQUESTED = "staff-evaluation-requested";
    /** Un candidat a répondu : le message n'est pas recopié dans l'e-mail, seulement un lien. */
    String STAFF_CANDIDATE_MESSAGE = "staff-candidate-message";

    /** Abonnement, pour les administrateurs de l'entreprise : quota, fin d'essai, nouvelle facture. */
    String STAFF_QUOTA_ALERT = "staff-quota-alert";
    String STAFF_TRIAL_ENDING = "staff-trial-ending";
    String STAFF_INVOICE_ISSUED = "staff-invoice-issued";
    /** L'éditeur a ouvert un accès de support en lecture seule. */
    String STAFF_SUPPORT_ACCESS = "staff-support-access";

    /** Lien de connexion à l'espace candidat. Fourni par la plateforme, comme les liens de données. */
    String PORTAL_LOGIN = "portal-login";

    /** Un collègue vous cite dans une note sur une candidature. */
    String STAFF_MENTION = "staff-mention";

    /** Une relance à faire aujourd'hui. */
    String STAFF_REMINDER = "staff-reminder";

    /** Circuit de validation d'une offre : décision attendue, puis réponse à la personne qui l'a demandée. */
    String STAFF_APPROVAL_REQUESTED = "staff-approval-requested";
    String STAFF_APPROVAL_GRANTED = "staff-approval-granted";
    String STAFF_APPROVAL_REFUSED = "staff-approval-refused";

    /** Décision collégiale : un avis est attendu. */
    String STAFF_DECISION_REQUESTED = "staff-decision-requested";

    /** Lettre d'offre à signer en ligne, puis code à usage unique et confirmation de signature. */
    String OFFER_LETTER = "offer-letter";
    String OFFER_LETTER_CODE = "offer-letter-code";
    String OFFER_LETTER_SIGNED = "offer-letter-signed";
    String STAFF_LETTER_SIGNED = "staff-letter-signed";
    String STAFF_LETTER_DECLINED = "staff-letter-declined";

    /** Invitation à passer un test en ligne, puis copie à corriger pour l'équipe. */
    String ASSESSMENT_INVITATION = "assessment-invitation";
    String STAFF_ASSESSMENT_SUBMITTED = "staff-assessment-submitted";

    /** Demander à un candidat s'il accepte que son profil soit gardé. */
    String TALENT_POOL_REQUEST = "talent-pool-request";
    /** Demande au candidat : accepte-t-il que son profil soit transmis à un client du cabinet ? */
    String AGENCY_SHARE_REQUEST = "agency-share-request";
    String STAFF_SHARE_ANSWERED = "staff-share-answered";
    String STAFF_PARTNERSHIP_INVITED = "staff-partnership-invited";
    String STAFF_PROFILE_RECEIVED = "staff-profile-received";

    /**
     * Destinataire et valeurs des variables d'un message.
     *
     * @param variables clés parmi {@code candidate.firstName}, {@code candidate.lastName}, {@code offer.title},
     *                  {@code stage.name}, {@code trackingUrl} et les variables d'entretien ; l'entreprise et
     *                  l'expéditeur sont ajoutés
     */
    record Envelope(String email, String name, String locale, UUID applicationId, UUID candidateId,
            Map<String, String> variables, UUID sentBy) {
    }

    /** Met en file un message construit à partir d'un modèle ; il est envoyé par le worker. */
    UUID sendTemplate(String templateKey, Envelope envelope);

    /** Invitation d'agenda jointe au message : {@code method} PUBLISH ou CANCEL (iTIP). */
    record Invitation(String method, String ics) {
    }

    UUID sendTemplate(String templateKey, Envelope envelope, Invitation invitation);

    /**
     * Comme {@link #sendTemplate}, pour un message qui contient un secret (lien de connexion ou de
     * signature, code à usage unique) : l'historique le garde avec ces variables masquées, et le texte
     * complet n'existe, chiffré, que jusqu'à l'envoi.
     */
    UUID sendConfidential(String templateKey, Envelope envelope, Set<String> confidential);

    /** Met en file un message rédigé par le recruteur (les variables restent disponibles). */
    UUID send(String subject, String body, Envelope envelope);

    /** Tous les échanges de ces candidatures, du plus récent au plus ancien. */
    List<MessageView> history(Collection<UUID> applicationIds);

    default List<MessageView> history(UUID applicationId) {
        return history(List.of(applicationId));
    }

    /** Ce que le candidat peut relire : les messages qui lui sont adressés et ses réponses. */
    List<MessageView> conversation(Collection<UUID> applicationIds);

    /** Réponse d'un candidat, depuis son lien de suivi ou son espace. */
    void receive(UUID applicationId, UUID candidateId, String body);

    /** Parmi ces candidatures, celles qui ont une réponse pas encore lue par l'équipe. */
    Set<UUID> withUnreadReplies(Collection<UUID> applicationIds);

    void markRepliesRead(Collection<UUID> applicationIds, UUID userId);

    /** Fusion de profils : l'historique suit le profil conservé. */
    void reassign(UUID fromCandidateId, UUID toCandidateId);

    /** Modèle fourni, ou modèle personnalisé de l'entreprise. */
    boolean templateExists(String templateKey);
}

package ma.talenthub.applications;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.upload.Uploads;

/** Candidatures de l'entreprise courante, pour les modules qui les complètent. */
public interface Applications {

    /** La candidature si l'utilisateur a le droit de la consulter ; « introuvable » sinon. */
    ApplicationRef requireVisible(UUID applicationId, CurrentUser user);

    Optional<ApplicationRef> find(UUID applicationId);

    /** Vrai si la candidature existe et que l'utilisateur a le droit de la consulter. */
    boolean canSee(UUID applicationId, CurrentUser user);

    /** Ces candidatures-là, doublons fusionnés et personnes effacées exclus. */
    List<ApplicationRef> byIds(Collection<UUID> ids);

    /** Étapes du pipeline d'une offre, dans l'ordre. */
    List<StageRef> stages(UUID offerId);

    List<ApplicationRef> byOffer(UUID offerId);

    /** Candidatures d'une personne, de la plus récente à la plus ancienne, doublons fusionnés exclus. */
    List<Candidacy> history(UUID candidateId);

    /** Candidatures d'une personne pour son espace : titre dans sa langue, état public, lien de suivi. */
    List<CandidateApplication> forCandidate(UUID candidateId, String locale);

    /** Candidatures qui ont ce CV en pièce jointe. */
    List<ApplicationRef> byDocument(UUID documentId);

    /** Score calculé par le classement et critères éliminatoires qu'il juge non remplis. */
    void applyScore(UUID applicationId, Integer score, List<UnmetCriterion> unmet);

    /**
     * Le candidat a signé sa lettre d'offre : la candidature en cours passe à l'étape « embauché » du
     * pipeline, s'il en a une.
     */
    void markHired(UUID applicationId);

    /**
     * Test réussi : la candidature en cours passe à l'étape suivante, si elle est toujours à l'étape qui a
     * envoyé ce test et que celle-ci le prévoit.
     */
    void advanceAfterTest(UUID applicationId, UUID assessmentId);

    /** Adresse de la page de suivi personnelle du candidat. */
    String trackingUrl(UUID applicationId);

    /** Ajoute une ligne au fil d'activité de la candidature ; {@code actorId} nul : le candidat ou le système. */
    void recordActivity(UUID applicationId, Activity activity, UUID actorId, Map<String, String> details);

    /**
     * Ajoute à une offre une personne transmise par un cabinet, avec son CV, sans lui écrire.
     *
     * @return la candidature créée
     */
    UUID addReferred(UUID offerId, CandidateContact contact, String agencyName, Uploads.Upload cv, CurrentUser user);

    /**
     * La personne a retiré l'accord donné à un cabinet : la candidature qui en venait se ferme et le CV
     * transmis est supprimé. Sans effet sur une embauche.
     */
    void retractReferred(UUID applicationId);
}

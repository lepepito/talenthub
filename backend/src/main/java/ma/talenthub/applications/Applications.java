package ma.talenthub.applications;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.shared.security.CurrentUser;

/** Candidatures de l'entreprise courante, pour les modules qui les complètent. */
public interface Applications {

    /** La candidature si l'utilisateur a le droit de la consulter ; « introuvable » sinon. */
    ApplicationRef requireVisible(UUID applicationId, CurrentUser user);

    Optional<ApplicationRef> find(UUID applicationId);

    List<ApplicationRef> byOffer(UUID offerId);

    /** Candidatures qui ont ce CV en pièce jointe. */
    List<ApplicationRef> byDocument(UUID documentId);

    /** Score calculé par le classement et critères éliminatoires qu'il juge non remplis. */
    void applyScore(UUID applicationId, Integer score, List<UnmetCriterion> unmet);
}

package ma.talenthub.candidates;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.shared.upload.Uploads;

/** Profils et documents des candidats de l'entreprise courante, pour les autres modules. */
public interface Candidates {

    /**
     * Retrouve le profil par son adresse e-mail, ou le crée. La demande n'étant pas authentifiée,
     * un profil existant n'est que complété : aucune valeur déjà connue n'est remplacée.
     */
    CandidateView register(CandidateContact contact);

    CandidateView get(UUID id);

    Map<UUID, CandidateView> byIds(Collection<UUID> ids);

    Optional<CandidateView> findByEmail(String email);

    /** Profils dont le nom, l'adresse ou le téléphone contiennent le texte cherché. */
    List<UUID> matching(String query);

    DocumentView addDocument(UUID candidateId, DocumentKind kind, Uploads.Upload upload);

    List<DocumentView> documents(UUID candidateId);

    DocumentContent document(UUID documentId);

    /** Jeton signé, valable peu de temps, pour télécharger un document sans compte. */
    String downloadToken(UUID documentId, Duration validity);
}

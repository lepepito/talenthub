package ma.talenthub.candidates;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

    /**
     * La personne, connectée à son espace, met à jour son profil : contrairement à {@link #register},
     * les valeurs connues sont remplacées. L'adresse e-mail, qui sert à se connecter, ne change pas.
     */
    void updateOwnProfile(UUID candidateId, CandidateContact contact);

    Map<UUID, CandidateView> byIds(Collection<UUID> ids);

    Optional<CandidateView> findByEmail(String email);

    /** Profils dont le nom, l'adresse ou le téléphone contiennent le texte cherché. */
    List<UUID> matching(String query);

    /** Autres profils qui semblent désigner la même personne, hors paires écartées. */
    List<PossibleDuplicate> possibleDuplicates(UUID candidateId);

    /** Parmi ces profils, ceux qui ont au moins un doublon possible. */
    Set<UUID> withPossibleDuplicates(Collection<UUID> candidateIds);

    /** Le recruteur confirme qu'il s'agit de deux personnes : la paire n'est plus proposée. */
    void dismissDuplicate(UUID candidateId, UUID otherId, UUID userId);

    /**
     * Fusion de deux profils : le premier reprend les documents et les coordonnées manquantes, le
     * second est conservé et redirige vers lui. Les autres modules déplacent leurs données avant.
     */
    void merge(UUID keptId, UUID absorbedId);

    /** Vrai pour un profil qui désigne une personne : identité connue et pas réuni avec un autre. */
    boolean isSearchable(UUID candidateId);

    /** Ces profils-là, par lots dans l'ordre des identifiants ; {@code after} nul pour commencer. */
    List<UUID> searchableAfter(UUID after, int limit);

    /** Profils à identité connue sans activité depuis cette date (profils absorbés exclus). */
    List<UUID> inactiveSince(Instant cutoff);

    /** Nombre de personnes dont l'identité a été effacée. */
    long anonymizedCount();

    /** Profils absorbés par celui-ci. */
    List<CandidateView> mergedInto(UUID candidateId);

    /** Complète les coordonnées manquantes d'après la lecture du CV. */
    void completeFromCv(UUID documentId, String phone, String city);

    DocumentView addDocument(UUID candidateId, DocumentKind kind, Uploads.Upload upload);

    List<DocumentView> documents(UUID candidateId);

    /** Supprime un document et son fichier (accord de transmission retiré). */
    void removeDocument(UUID documentId);

    DocumentContent document(UUID documentId);

    /** Jeton signé, valable peu de temps, pour télécharger un document sans compte. */
    String downloadToken(UUID documentId, Duration validity);
}

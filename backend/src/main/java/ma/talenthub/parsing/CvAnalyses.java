package ma.talenthub.parsing;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.offers.EducationLevel;

/** Analyses des CV de l'entreprise courante. */
public interface CvAnalyses {

    /** Met l'analyse en file d'attente ; sans effet si le document a déjà été analysé. */
    void request(UUID documentId);

    Optional<CvAnalysisView> find(UUID documentId);

    Map<UUID, CvAnalysisView> byDocuments(Collection<UUID> documentIds);

    /**
     * Correction par un recruteur, ou saisie manuelle quand l'analyse a échoué. Les champs absents
     * ({@code null}) sont conservés.
     */
    CvAnalysisView correct(UUID documentId, Correction correction);

    /** Relance l'analyse automatique ; les corrections manuelles sont alors remplacées. */
    void retry(UUID documentId);

    record Correction(Integer experienceMonths, EducationLevel educationLevel, List<String> skills,
            List<CvProfile.LanguageSkill> languages, String city) {
    }
}

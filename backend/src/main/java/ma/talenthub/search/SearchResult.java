package ma.talenthub.search;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.Availability;
import ma.talenthub.offers.EducationLevel;

/**
 * Résultats et répartition par facette. La clé d'une facette est {@code skills}, {@code cities},
 * {@code availability}, {@code experience}, {@code education}, {@code languages}, {@code tags} ou
 * {@code pools} (identifiants des viviers).
 */
public record SearchResult(long total, int page, int size, List<Candidate> results,
        Map<String, List<FacetValue>> facets) {

    /**
     * @param applicationId dernière candidature, pour ouvrir la fiche
     * @param matchedSkills compétences trouvées par le texte cherché
     * @param excerpts      extraits du CV ; les mots trouvés sont entre les caractères U+0002 et U+0003
     */
    public record Candidate(UUID candidateId, UUID applicationId, UUID offerId, String offerTitle, String firstName,
            String lastName, String headline, String city, Integer experienceMonths, EducationLevel education,
            Availability availability, List<String> languages, List<String> skills, List<String> matchedSkills,
            List<String> excerpts, Instant lastAppliedAt, int applications, List<String> tags) {
    }

    public record FacetValue(String value, long count) {
    }
}

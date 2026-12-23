package ma.talenthub.search.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ce que l'index retient d'un candidat : uniquement ce qui sert à le retrouver. Les champs absents
 * ({@code null}) ne sont pas écrits. Le titre des offres n'est pas indexé : chercher « Java » doit
 * trouver ceux qui le connaissent, pas tous ceux qui ont répondu à une offre Java.
 *
 * @param applicationId dernière candidature, ouverte depuis les résultats
 */
record IndexedCandidate(UUID candidateId, String name, String email, String headline, String city,
        List<String> skills, List<String> languages, String education, Integer experienceMonths,
        String availability, UUID applicationId, UUID offerId, int applications,
        Instant lastAppliedAt, String text, String letters, List<String> tags, List<String> pools) {

    Map<String, Object> source() {
        Map<String, Object> source = new LinkedHashMap<>();
        put(source, "name", name);
        put(source, "email", email);
        put(source, "headline", headline);
        put(source, "city", city);
        put(source, "skills", skills);
        put(source, "languages", languages);
        put(source, "education", education);
        put(source, "experienceMonths", experienceMonths);
        put(source, "availability", availability);
        put(source, "applicationId", applicationId == null ? null : applicationId.toString());
        put(source, "offerId", offerId == null ? null : offerId.toString());
        put(source, "applications", applications);
        put(source, "lastAppliedAt", lastAppliedAt == null ? null : lastAppliedAt.toString());
        put(source, "text", text);
        put(source, "letters", letters);
        put(source, "tags", tags);
        put(source, "pools", pools);
        return source;
    }

    private static void put(Map<String, Object> source, String field, Object value) {
        if (value != null) {
            source.put(field, value);
        }
    }
}

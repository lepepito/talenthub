package ma.talenthub.search;

import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.Availability;
import ma.talenthub.offers.EducationLevel;

/**
 * Une recherche dans la CVthèque. Compétences, langues et étiquettes se cumulent (toutes exigées) ;
 * villes, disponibilités, formations, niveaux d'expérience et viviers sont des choix (l'un ou l'autre).
 *
 * @param q    texte libre : {@code "spring boot" -php}
 * @param page à partir de 0
 */
public record CandidateSearch(String q, List<String> skills, List<String> cities, List<Availability> availability,
        List<ExperienceBand> experience, List<EducationLevel> education, List<String> languages, List<String> tags,
        List<UUID> pools, int page, int size) {

    /** Tranches d'expérience professionnelle, en mois. */
    public enum ExperienceBand {
        /** Moins de 3 ans. */
        JUNIOR(0, 36),
        /** De 3 à 6 ans. */
        CONFIRMED(36, 72),
        /** De 6 à 10 ans. */
        SENIOR(72, 120),
        /** 10 ans et plus. */
        EXPERT(120, null);

        private final int fromMonths;
        private final Integer toMonths;

        ExperienceBand(int fromMonths, Integer toMonths) {
            this.fromMonths = fromMonths;
            this.toMonths = toMonths;
        }

        public int fromMonths() {
            return fromMonths;
        }

        /** Exclu ; {@code null} : sans limite. */
        public Integer toMonths() {
            return toMonths;
        }
    }
}

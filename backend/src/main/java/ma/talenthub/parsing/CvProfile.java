package ma.talenthub.parsing;

import java.util.List;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;

/**
 * Ce que l'analyse a compris d'un CV. Les valeurs non trouvées sont {@code null} : elles ne sont
 * jamais devinées.
 *
 * @param headline         intitulé de poste affiché en tête du CV
 * @param experienceMonths expérience professionnelle hors stages, ou {@code null} si aucune date
 * @param internshipMonths durée cumulée des stages
 */
public record CvProfile(String firstName, String lastName, String email, String phone, String city, String headline,
        Integer experienceMonths, int internshipMonths, EducationLevel educationLevel, List<Experience> experiences,
        List<Education> education, List<SkillMention> skills, List<LanguageSkill> languages) {

    /** Mois au format {@code AAAA-MM} ; {@code end} vaut {@code null} pour un poste en cours. */
    public record Experience(String title, String organization, String start, String end, int months,
            boolean internship) {
    }

    public record Education(String label, EducationLevel level, boolean ongoing) {
    }

    /**
     * Compétence reconnue.
     *
     * @param term  l'expression trouvée dans le CV
     * @param start position dans le texte extrait, pour la surligner ; -1 pour une saisie manuelle
     * @param basic le CV ne la cite que comme une notion (« Notions : Java »)
     */
    public record SkillMention(String id, String name, String term, int start, int end, Boolean basic) {

        public SkillMention {
            // Absent des analyses enregistrées avant que le niveau soit lu.
            basic = basic != null && basic;
        }
    }

    /** {@code level} vaut {@code null} quand le CV cite la langue sans préciser le niveau. */
    public record LanguageSkill(String code, LanguageLevel level) {
    }

    public static CvProfile empty() {
        return new CvProfile(null, null, null, null, null, null, null, 0, null, List.of(), List.of(), List.of(),
                List.of());
    }
}

package ma.talenthub.matching.domain;

/**
 * Un critère de l'offre et la façon dont la candidature y répond.
 *
 * @param key      identifiant stable du critère dans l'offre, repris par les corrections
 * @param label    nom de la compétence ou code de la langue ; {@code null} pour les autres
 * @param required critère éliminatoire de l'offre
 * @param ratio    part remplie, de 0 à 1 ; {@code null} si le critère n'est pas compté
 * @param expected valeur demandée (années, niveau, ville, salaire, métier)
 * @param found    valeur lue dans la candidature
 * @param note     précision sur la façon dont le critère a été évalué
 */
public record Criterion(String key, Kind kind, String label, int weight, boolean required, Double ratio,
        String expected, String found, Note note) {

    public enum Kind {
        SKILL,
        EXPERIENCE,
        EDUCATION,
        LANGUAGE,
        LOCATION,
        SALARY,
        TITLE
    }

    public enum Note {
        /** Compétence impliquée par une autre, nommée dans {@code found}. */
        IMPLIED,
        /** Compétence que le CV ne cite que comme une notion : comptée à moitié. */
        BASIC,
        /** Langue non citée, mais le CV est rédigé dans cette langue. */
        CV_LANGUAGE,
        /** Langue citée sans niveau. */
        LEVEL_UNKNOWN,
        /** Ville de la même agglomération. */
        SAME_AREA,
        /** Métier proche de celui de l'offre. */
        RELATED_ROLE,
        /** Expérience ou diplôme absent du CV : compté à moitié, pour ne pas récompenser le silence. */
        NOT_FOUND
    }

    /** Éliminatoire et clairement non rempli : un doute ne signale pas la candidature. */
    boolean unmet() {
        return required && ratio != null && ratio < 1 && note != Note.CV_LANGUAGE && note != Note.LEVEL_UNKNOWN;
    }
}

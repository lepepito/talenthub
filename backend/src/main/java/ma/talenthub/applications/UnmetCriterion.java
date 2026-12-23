package ma.talenthub.applications;

/**
 * Critère éliminatoire de l'offre que le CV ne montre pas. Il ne refuse jamais une candidature : il la
 * signale au recruteur.
 *
 * @param label    nom de la compétence, ou code de la langue
 * @param expected niveau attendu pour une langue, sinon {@code null}
 */
public record UnmetCriterion(Kind kind, String label, String expected) {

    public enum Kind {
        SKILL,
        /** Compétence exigée dont le CV ne montre que des notions. */
        SKILL_BASIC,
        LANGUAGE
    }
}

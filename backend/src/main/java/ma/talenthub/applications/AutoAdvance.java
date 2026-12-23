package ma.talenthub.applications;

/** Règle qui fait passer seule une candidature à l'étape suivante. */
public enum AutoAdvance {
    NONE,
    /** À la réception, quand toutes les questions éliminatoires sont satisfaites. */
    KNOCKOUT_PASSED
}

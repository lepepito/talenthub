package ma.talenthub.applications;

/** Résultat des questions éliminatoires : le système signale, seul le recruteur écarte. */
public enum KnockoutStatus {
    PASSED,
    TO_REVIEW,
    /** Le recruteur garde la candidature malgré une réponse éliminatoire. */
    OVERRIDDEN,
    /** Le recruteur a confirmé l'élimination. */
    CONFIRMED
}

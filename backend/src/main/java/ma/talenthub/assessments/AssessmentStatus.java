package ma.talenthub.assessments;

/** Vie d'un test envoyé. */
public enum AssessmentStatus {
    /** Envoyé, pas encore commencé. */
    SENT,
    /** En cours : le temps s'écoule. */
    STARTED,
    /** Remis, des réponses attendent une correction à la main. */
    SUBMITTED,
    GRADED,
    CANCELLED,
    /** Pas commencé avant la date limite. */
    EXPIRED
}

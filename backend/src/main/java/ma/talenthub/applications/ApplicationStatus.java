package ma.talenthub.applications;

public enum ApplicationStatus {
    ACTIVE,
    HIRED,
    REJECTED,
    WITHDRAWN,
    /** Doublon réuni avec une autre candidature à la même offre : conservé pour l'historique. */
    MERGED
}

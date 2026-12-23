package ma.talenthub.interviews;

/** Situation de l'événement d'un intervenant dans son agenda. */
public enum CalendarState {
    /** Pas d'agenda relié. */
    NONE,
    /** Événement à écrire. */
    PENDING,
    OK,
    MOVED,
    DELETED,
    CONFLICT,
    ERROR
}

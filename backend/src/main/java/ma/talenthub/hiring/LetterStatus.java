package ma.talenthub.hiring;

/**
 * Suivi de la signature. {@code VIEWED} et {@code EXPIRED} se déduisent des dates : la base ne garde
 * que les autres.
 */
public enum LetterStatus {
    DRAFT,
    SENT,
    VIEWED,
    SIGNED,
    DECLINED,
    EXPIRED,
    CANCELLED
}

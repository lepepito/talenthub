package ma.talenthub.shared.privacy;

/** Pourquoi les données d'une personne sont effacées. */
public enum Erasure {
    /** La durée de conservation est écoulée. */
    RETENTION,
    /** La personne l'a demandé. */
    REQUEST,
    /** L'administrateur de l'entreprise l'a décidé, par exemple à la suite d'une demande écrite. */
    ADMIN
}

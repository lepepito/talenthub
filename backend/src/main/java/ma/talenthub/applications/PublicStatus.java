package ma.talenthub.applications;

/** État d'une candidature présenté au candidat : sans les noms d'étapes internes à l'entreprise. */
public enum PublicStatus {
    RECEIVED,
    IN_REVIEW,
    ASSESSMENT,
    INTERVIEW,
    OFFER,
    HIRED,
    NOT_SELECTED,
    WITHDRAWN
}

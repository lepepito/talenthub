package ma.talenthub.shared.quota;

/** Ressource limitée par le forfait. */
public enum Metric {
    /** Offres publiées en même temps. */
    OFFERS,
    /** Comptes actifs. */
    USERS,
    /** Candidatures reçues dans le mois. */
    APPLICATIONS
}

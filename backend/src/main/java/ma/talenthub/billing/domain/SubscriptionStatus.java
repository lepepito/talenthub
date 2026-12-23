package ma.talenthub.billing.domain;

public enum SubscriptionStatus {
    /** Essai gratuit : après sa fin, plus de publication ni de nouveau compte tant qu'aucun forfait n'est choisi. */
    TRIAL,
    /** Forfait choisi, facturé chaque mois. */
    ACTIVE,
    /** Suspendu par l'éditeur : rien de nouveau n'est publié ni reçu, les données restent consultables. */
    SUSPENDED
}

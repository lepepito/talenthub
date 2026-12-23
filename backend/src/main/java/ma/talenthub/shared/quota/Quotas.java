package ma.talenthub.shared.quota;

/** Limites du forfait de l'entreprise courante, appliquées par le module des abonnements. */
public interface Quotas {

    /**
     * À appeler avant de publier une offre ou d'activer un compte : refuse (409) si le forfait ne le
     * permet pas. L'abonnement reste verrouillé jusqu'à la fin de la transaction, pour que deux
     * actions simultanées ne dépassent pas la limite.
     *
     * @param metric {@link Metric#OFFERS} ou {@link Metric#USERS}
     */
    void requireRoom(Metric metric);

    /** Les candidatures ne sont refusées que si l'abonnement de l'entreprise est suspendu. */
    boolean acceptingApplications();
}

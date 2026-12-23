/**
 * Abonnements (E5) : forfaits, abonnement de chaque entreprise, quotas, alertes et factures
 * mensuelles, et console de l'éditeur. Les limites sont appliquées par les autres modules à travers
 * {@code shared.quota}, pour que personne ne dépende de ce module.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Abonnements")
package ma.talenthub.billing;

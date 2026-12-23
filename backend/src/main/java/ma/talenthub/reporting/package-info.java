/**
 * Tableaux de bord (E4) et dépenses de recrutement. Les indicateurs sont des agrégats SQL en lecture
 * seule sur les tables des autres modules, sous la même politique d'isolation entre entreprises.
 * Personne ne dépend de ce module.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Pilotage")
package ma.talenthub.reporting;

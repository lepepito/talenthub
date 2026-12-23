package ma.talenthub.evaluations.domain;

import java.util.UUID;

/**
 * La note d'un évaluateur sur un critère, de 1 à 4 ({@code null} : non évalué). Le libellé et le poids
 * sont copiés : modifier la grille ensuite ne change pas ce qui a été jugé.
 */
public record Rating(UUID criterionId, String label, int weight, Integer score, String note) {
}

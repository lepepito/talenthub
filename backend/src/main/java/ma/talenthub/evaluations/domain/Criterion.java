package ma.talenthub.evaluations.domain;

import java.util.UUID;

/** Un critère de la grille d'une étape ; le poids va de 1 à 5. */
public record Criterion(UUID id, String label, int weight) {
}

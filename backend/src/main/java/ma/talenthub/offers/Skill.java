package ma.talenthub.offers;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Compétence recherchée.
 *
 * @param weight   importance dans le score, de 1 à 5
 * @param required critère éliminatoire : son absence demande la validation du recruteur
 */
public record Skill(@NotBlank @Size(max = 60) String name, @Min(1) @Max(5) int weight, boolean required) {
}

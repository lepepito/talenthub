package ma.talenthub.offers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Texte d'une offre dans une autre langue que sa langue principale. */
public record Translation(@NotBlank @Size(max = 150) String title, @Size(max = 300) String summary,
        @NotBlank @Size(max = 20000) String description) {
}

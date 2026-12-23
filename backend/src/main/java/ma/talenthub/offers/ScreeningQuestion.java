package ma.talenthub.offers;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Question de présélection posée au candidat.
 *
 * @param eliminatory     une réponse non acceptée place la candidature « à valider »
 * @param acceptedAnswers réponses acceptées (oui/non : « yes » ou « no » ; choix : des options)
 * @param minimum         valeur minimale acceptée pour une question numérique
 */
public record ScreeningQuestion(UUID id, @NotBlank @Size(max = 300) String label, @NotNull QuestionType type,
        @Size(max = 10) List<@NotBlank @Size(max = 100) String> options, boolean required, boolean eliminatory,
        @Size(max = 10) List<@NotBlank @Size(max = 100) String> acceptedAnswers, BigDecimal minimum) {
}

package ma.talenthub.applications.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import ma.talenthub.offers.QuestionType;

/** Pourquoi une candidature est à vérifier : la question, la réponse et ce qui était attendu. */
public record KnockoutReason(UUID questionId, String label, QuestionType type, String answer, List<String> accepted,
        BigDecimal minimum) {
}

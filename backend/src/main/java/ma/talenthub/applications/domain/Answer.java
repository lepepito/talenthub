package ma.talenthub.applications.domain;

import java.util.UUID;
import ma.talenthub.offers.QuestionType;

/** Réponse gardée avec l'intitulé posé, même si l'offre change ensuite. */
public record Answer(UUID questionId, String label, QuestionType type, String value) {
}

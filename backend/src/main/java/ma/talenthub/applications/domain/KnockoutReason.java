package ma.talenthub.applications.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.UnmetCriterion;
import ma.talenthub.offers.QuestionType;

/**
 * Pourquoi une candidature est à vérifier : une question éliminatoire (la réponse et ce qui était
 * attendu), ou une compétence ou une langue exigée que le CV ne montre pas.
 *
 * @param label intitulé de la question, nom de la compétence ou code de la langue
 * @param kind  absent des candidatures enregistrées avant le classement : une question
 */
public record KnockoutReason(UUID questionId, String label, QuestionType type, String answer, List<String> accepted,
        BigDecimal minimum, Kind kind) {

    public enum Kind {
        QUESTION,
        SKILL,
        SKILL_BASIC,
        LANGUAGE
    }

    public KnockoutReason {
        kind = kind == null ? Kind.QUESTION : kind;
        accepted = accepted == null ? List.of() : accepted;
    }

    static KnockoutReason criterion(UnmetCriterion criterion) {
        return new KnockoutReason(null, criterion.label(), null, null,
                criterion.expected() == null ? List.of() : List.of(criterion.expected()), null,
                Kind.valueOf(criterion.kind().name()));
    }
}

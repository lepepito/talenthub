package ma.talenthub.applications.domain;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.offers.ScreeningQuestion;
import ma.talenthub.shared.web.ApiException;

/** Questions de présélection : contrôle des réponses et critères éliminatoires. */
final class Screening {

    private static final Set<String> YES_NO = Set.of("yes", "no");

    private Screening() {
    }

    /**
     * @param requireAll faux pour l'envoi d'un partenaire, qui n'a pas toujours posé les questions : la
     *                   réponse manquante à une question éliminatoire met alors la candidature à vérifier
     */
    static List<Answer> answers(List<ScreeningQuestion> questions, Map<UUID, String> given, boolean requireAll) {
        List<Answer> answers = new ArrayList<>();
        for (ScreeningQuestion question : questions) {
            String value = given == null ? null : given.get(question.id());
            value = value == null ? "" : value.strip();
            if (value.isEmpty()) {
                if (question.required() && requireAll) {
                    throw ApiException.badRequest("application.answer_required",
                            "Réponse manquante : " + question.label());
                }
                continue;
            }
            boolean valid = switch (question.type()) {
                case YES_NO -> YES_NO.contains(value);
                case CHOICE -> question.options().contains(value);
                case NUMBER -> number(value) != null;
                case TEXT -> value.length() <= 2000;
            };
            if (!valid) {
                throw ApiException.badRequest("application.answer_invalid", "Réponse invalide : " + question.label());
            }
            answers.add(new Answer(question.id(), question.label(), question.type(), value));
        }
        return answers;
    }

    /** Questions éliminatoires non satisfaites (une réponse absente compte comme non satisfaite). */
    static List<KnockoutReason> failures(List<ScreeningQuestion> questions, List<Answer> answers) {
        List<KnockoutReason> failures = new ArrayList<>();
        for (ScreeningQuestion question : questions) {
            if (!question.eliminatory()) {
                continue;
            }
            String value = answers.stream()
                    .filter(a -> a.questionId().equals(question.id()))
                    .map(Answer::value)
                    .findFirst()
                    .orElse(null);
            boolean met = value != null && switch (question.type()) {
                case YES_NO, CHOICE -> question.acceptedAnswers().contains(value);
                case NUMBER -> question.minimum() == null || number(value).compareTo(question.minimum()) >= 0;
                case TEXT -> true;
            };
            if (!met) {
                failures.add(new KnockoutReason(question.id(), question.label(), question.type(), value,
                        question.acceptedAnswers(), question.minimum(), KnockoutReason.Kind.QUESTION));
            }
        }
        return failures;
    }

    private static final BigDecimal LIMIT = BigDecimal.valueOf(1_000_000_000);

    private static BigDecimal number(String value) {
        // Borné avant conversion : « 1e999999999 » coûterait cher à comparer.
        if (!value.matches("-?[0-9]{1,10}([.,][0-9]{1,4})?")) {
            return null;
        }
        BigDecimal number = new BigDecimal(value.replace(',', '.'));
        return number.abs().compareTo(LIMIT) <= 0 ? number : null;
    }
}

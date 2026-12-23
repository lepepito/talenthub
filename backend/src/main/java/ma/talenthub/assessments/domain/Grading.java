package ma.talenthub.assessments.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import ma.talenthub.assessments.QuestionType;

/**
 * Barème, simple et explicable :
 * <ul>
 * <li>choix unique : tous les points si la bonne réponse est cochée ;</li>
 * <li>choix multiples : les bonnes réponses cochées moins les mauvaises, rapportées au nombre de
 * bonnes réponses, jamais en dessous de zéro ;</li>
 * <li>code et réponses libres : notés à la main ; laissés vides, ils valent zéro.</li>
 * </ul>
 * La note finale est le total des points obtenus rapporté au total possible, sur 100.
 */
final class Grading {

    private Grading() {
    }

    /** Notes connues sans correcteur : les choix, et zéro pour les questions laissées sans réponse. */
    static Map<String, Grade> automatic(List<Question> questions, Map<String, Answer> answers) {
        Map<String, Grade> grades = new LinkedHashMap<>();
        for (Question question : questions) {
            Answer answer = answers.get(question.id());
            if (question.type().automatic()) {
                grades.put(question.id(), new Grade(choices(question, answer), null));
            } else if (answer == null || answer.empty()) {
                grades.put(question.id(), new Grade(BigDecimal.ZERO, null));
            }
        }
        return grades;
    }

    static boolean complete(List<Question> questions, Map<String, Grade> grades) {
        return questions.stream().allMatch(q -> grades.containsKey(q.id()));
    }

    /** Note sur 100, quand toutes les questions sont notées. */
    static int score(List<Question> questions, Map<String, Grade> grades) {
        BigDecimal total = BigDecimal.valueOf(questions.stream().mapToInt(Question::points).sum());
        BigDecimal obtained = questions.stream()
                .map(q -> grades.get(q.id()).points())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return obtained.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.HALF_UP).intValueExact();
    }

    static BigDecimal choices(Question question, Answer answer) {
        if (answer == null || answer.choices().isEmpty()) {
            return BigDecimal.ZERO;
        }
        Set<String> correct = question.options().stream()
                .filter(Question.Option::correct)
                .map(Question.Option::id)
                .collect(Collectors.toSet());
        Set<String> chosen = new HashSet<>(answer.choices());
        if (question.type() == QuestionType.SINGLE_CHOICE) {
            return chosen.size() == 1 && correct.containsAll(chosen)
                    ? BigDecimal.valueOf(question.points())
                    : BigDecimal.ZERO;
        }
        long right = chosen.stream().filter(correct::contains).count();
        long wrong = chosen.size() - right;
        if (right <= wrong) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(question.points() * (right - wrong))
                .divide(BigDecimal.valueOf(correct.size()), 2, RoundingMode.HALF_UP);
    }
}

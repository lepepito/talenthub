package ma.talenthub.assessments.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import ma.talenthub.assessments.QuestionType;
import org.junit.jupiter.api.Test;

class GradingTest {

    private static final Question SINGLE = choice("s", QuestionType.SINGLE_CHOICE, 2, true, false, false);
    private static final Question MULTIPLE = choice("m", QuestionType.MULTIPLE_CHOICE, 3, true, true, false, false);
    private static final Question OPEN = new Question("o", QuestionType.OPEN, "Pourquoi ?", 5, null, null, null);

    @Test
    void aSingleChoiceIsAllOrNothing() {
        assertThat(Grading.choices(SINGLE, answer("a"))).isEqualByComparingTo("2");
        assertThat(Grading.choices(SINGLE, answer("b"))).isEqualByComparingTo("0");
        assertThat(Grading.choices(SINGLE, answer())).isEqualByComparingTo("0");
        assertThat(Grading.choices(SINGLE, null)).isEqualByComparingTo("0");
    }

    @Test
    void wrongBoxesCancelRightOnes() {
        assertThat(Grading.choices(MULTIPLE, answer("a", "b"))).isEqualByComparingTo("3");
        assertThat(Grading.choices(MULTIPLE, answer("a"))).isEqualByComparingTo("1.5");
        assertThat(Grading.choices(MULTIPLE, answer("a", "b", "c"))).isEqualByComparingTo("1.5");
        assertThat(Grading.choices(MULTIPLE, answer("a", "c"))).isEqualByComparingTo("0");
        // Tout cocher ne rapporte rien quand les mauvaises réponses sont aussi nombreuses que les bonnes.
        assertThat(Grading.choices(MULTIPLE, answer("a", "b", "c", "d"))).isEqualByComparingTo("0");
    }

    @Test
    void theScoreWaitsForTheCorrectorExceptForEmptyAnswers() {
        List<Question> questions = List.of(SINGLE, MULTIPLE, OPEN);
        Map<String, Grade> waiting = Grading.automatic(questions,
                Map.of("s", answer("a"), "m", answer("a"), "o", new Answer(null, "Parce que.")));
        assertThat(waiting).containsOnlyKeys("s", "m");
        assertThat(Grading.complete(questions, waiting)).isFalse();

        Map<String, Grade> empty = Grading.automatic(questions, Map.of("s", answer("a"), "m", answer("a")));
        assertThat(empty.get("o").points()).isEqualByComparingTo("0");
        assertThat(Grading.complete(questions, empty)).isTrue();
        // (2 + 1,5 + 0) sur 10, soit 35.
        assertThat(Grading.score(questions, empty)).isEqualTo(35);
        empty.put("o", new Grade(new BigDecimal("4.25"), null));
        assertThat(Grading.score(questions, empty)).isEqualTo(78);
    }

    private static Question choice(String id, QuestionType type, int points, boolean... correct) {
        String letters = "abcdefgh";
        Question.Option[] options = new Question.Option[correct.length];
        for (int i = 0; i < correct.length; i++) {
            String option = letters.substring(i, i + 1);
            options[i] = new Question.Option(option, "Réponse " + option, correct[i]);
        }
        return new Question(id, type, "Laquelle ?", points, Arrays.asList(options), null, null);
    }

    private static Answer answer(String... choices) {
        return new Answer(List.of(choices), null);
    }
}

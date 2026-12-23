package ma.talenthub.assessments.domain;

import java.util.List;
import ma.talenthub.assessments.QuestionType;

/**
 * Une question d'un test.
 *
 * @param options      réponses proposées d'une question à choix, sinon vide
 * @param codeLanguage langage attendu d'un exercice de code, sinon {@code null}
 * @param starterCode  code de départ proposé au candidat, ou {@code null}
 */
public record Question(String id, QuestionType type, String prompt, int points, List<Option> options,
        String codeLanguage, String starterCode) {

    public record Option(String id, String label, boolean correct) {
    }

    public Question {
        options = options == null ? List.of() : List.copyOf(options);
    }
}

package ma.talenthub.assessments.domain;

import java.util.List;

/** Réponse à une question : des options cochées, ou un texte (réponse libre, code). */
public record Answer(List<String> choices, String text) {

    public Answer {
        choices = choices == null ? List.of() : List.copyOf(choices);
    }

    boolean empty() {
        return choices.isEmpty() && (text == null || text.isBlank());
    }
}

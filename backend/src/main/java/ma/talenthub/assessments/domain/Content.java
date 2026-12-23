package ma.talenthub.assessments.domain;

import java.util.List;

/** Ce que le candidat reçoit : figé à l'envoi. */
record Content(String title, String instructions, String language, List<Question> questions) {
}

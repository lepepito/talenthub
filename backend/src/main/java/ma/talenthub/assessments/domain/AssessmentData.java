package ma.talenthub.assessments.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.assessments.AssessmentStatus;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Les copies d'un candidat sont dans son export. À l'effacement, les réponses et les remarques
 * disparaissent ; les dates et la note restent pour les statistiques.
 */
@Component
@Order(66)
class AssessmentData implements PersonalData {

    record Reponse(String question, String reponse, String remarque) {
    }

    record Test(String titre, AssessmentStatus etat, Instant envoyeLe, Instant commenceLe, Instant remisLe,
            Integer note, List<Reponse> reponses) {
    }

    private final AssessmentSessionRepository sessions;

    AssessmentData(AssessmentSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    public String section() {
        return "tests";
    }

    @Override
    public Object export(DataSubject subject) {
        return sessions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                .map(s -> new Test(s.content().title(), s.status(), s.sentAt(), s.startedAt(), s.submittedAt(),
                        s.score(), answers(s)))
                .toList();
    }

    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return sessions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).stream()
                .flatMap(s -> Stream.of(s.startedAt(), s.submittedAt()))
                .filter(Objects::nonNull)
                .max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        sessions.findByApplicationIdInOrderByCreatedAt(subject.applicationIds()).forEach(AssessmentSession::forget);
    }

    private static List<Reponse> answers(AssessmentSession session) {
        return session.questions().stream()
                .filter(q -> session.answers().containsKey(q.id()))
                .map(q -> {
                    Answer answer = session.answers().get(q.id());
                    Grade grade = session.grades().get(q.id());
                    String text = q.type().automatic()
                            ? q.options().stream()
                                    .filter(o -> answer.choices().contains(o.id()))
                                    .map(Question.Option::label)
                                    .collect(Collectors.joining(" ; "))
                            : answer.text();
                    return new Reponse(q.prompt(), text, grade == null ? null : grade.comment());
                })
                .toList();
    }
}

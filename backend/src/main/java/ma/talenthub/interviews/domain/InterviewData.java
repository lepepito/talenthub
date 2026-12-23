package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Entretiens d'une personne, y compris les événements écrits dans les agendas des intervenants. */
@Component
@Order(60)
class InterviewData implements PersonalData {

    record Entretien(String statut, String format, Instant debut, String lieu, String consignes,
            String votreMessage, String votreFuseauHoraire, Instant proposeLe) {
    }

    private final InterviewRepository interviews;
    private final InterviewService service;
    private final JobQueue jobs;
    private final Clock clock;

    InterviewData(InterviewRepository interviews, InterviewService service, JobQueue jobs, Clock clock) {
        this.interviews = interviews;
        this.service = service;
        this.jobs = jobs;
        this.clock = clock;
    }

    @Override
    public String section() {
        return "entretiens";
    }

    @Override
    public Object export(DataSubject subject) {
        return all(subject).stream()
                .map(i -> new Entretien(i.status().name(), i.mode().name(), i.startsAt(), i.location(), i.note(),
                        i.candidateMessage(), i.candidateTimeZone(), i.getCreatedAt()))
                .toList();
    }

    @Override
    public Optional<Instant> lastActivity(DataSubject subject) {
        return all(subject).stream()
                .flatMap(i -> Stream.of(i.getCreatedAt(), i.startsAt()))
                .filter(t -> t != null)
                .max(Instant::compareTo);
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        UUID actor = CurrentUser.fromContext().map(CurrentUser::userId).orElse(null);
        Instant now = clock.instant();
        for (Interview interview : all(subject)) {
            boolean upcoming = interview.status() == InterviewStatus.PROPOSED
                    || interview.status() == InterviewStatus.CONFIRMED && interview.endsAt().isAfter(now);
            if (upcoming) {
                service.cancelForErasure(interview, actor);
            }
            interview.eraseText();
            // Les agendas gardent sinon le nom du candidat, même pour les entretiens passés.
            jobs.enqueue(CalendarForgetJob.TYPE, Map.of("interviewId", interview.getId().toString()));
        }
    }

    private List<Interview> all(DataSubject subject) {
        return interviews.findByApplicationIdInOrderByCreatedAt(subject.applicationIds());
    }
}

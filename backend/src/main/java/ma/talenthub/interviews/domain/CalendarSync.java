package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.Applications;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.caldav.CalDavException;
import ma.talenthub.interviews.caldav.ICalendars;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Compare un entretien confirmé avec les agendas des intervenants (D2) : événement déplacé ou
 * supprimé, nouvel événement qui chevauche. Rien n'est changé en silence : le recruteur décide.
 */
@Component
class CalendarSync {

    private static final Logger log = LoggerFactory.getLogger(CalendarSync.class);
    private static final Duration AROUND = Duration.ofDays(1);
    /** Signalements venant des agendas, effacés d'eux-mêmes quand tout rentre dans l'ordre. */
    private static final Set<Attention> CALENDAR_ATTENTIONS = EnumSet.of(Attention.EVENT_MOVED,
            Attention.EVENT_DELETED, Attention.CONFLICT, Attention.CALENDAR_UNAVAILABLE);
    private static final Set<CalendarState> WATCHED = EnumSet.of(CalendarState.OK, CalendarState.MOVED,
            CalendarState.DELETED, CalendarState.CONFLICT, CalendarState.ERROR);

    private record Target(UUID participantId, String eventUrl, String calendarUrl, CalDavClient.Credentials credentials,
            WorkHours hours, UUID userId) {
    }

    private record Snapshot(String uid, Instant start, Instant end, List<Target> targets) {
    }

    private record Reading(Target target, CalendarState state, String etag, Instant movedStart, Instant movedEnd,
            List<Interval> conflicts, String error) {

        static Reading of(Target target, CalendarState state, String etag) {
            return new Reading(target, state, etag, null, null, List.of(), null);
        }
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final AgendaRepository agendaRepository;
    private final AgendaService agendas;
    private final Applications applications;
    private final InterviewNotifier notifier;
    private final CalDavClient caldav;
    private final Clock clock;
    private final TransactionTemplate transaction;

    CalendarSync(InterviewRepository interviews, InterviewParticipantRepository participants,
            AgendaRepository agendaRepository, AgendaService agendas, Applications applications,
            InterviewNotifier notifier, CalDavClient caldav, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.agendaRepository = agendaRepository;
        this.agendas = agendas;
        this.applications = applications;
        this.notifier = notifier;
        this.caldav = caldav;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** À appeler hors transaction. */
    void sync(UUID interviewId) {
        Snapshot snapshot = transaction.execute(status -> snapshot(interviewId));
        if (snapshot == null) {
            return;
        }
        List<Reading> readings = snapshot.targets().stream().map(t -> read(snapshot, t)).toList();
        transaction.executeWithoutResult(status -> apply(interviewId, snapshot, readings));
    }

    private Snapshot snapshot(UUID interviewId) {
        Interview interview = interviews.findById(interviewId).orElse(null);
        if (interview == null || interview.status() != InterviewStatus.CONFIRMED
                || !interview.endsAt().isAfter(clock.instant())) {
            return null;
        }
        List<InterviewParticipant> team = participants.findByInterviewId(interviewId);
        Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
        List<Target> targets = new ArrayList<>();
        for (InterviewParticipant participant : team) {
            Agenda agenda = calendars.get(participant.userId());
            if (agenda != null && agenda.connected() && WATCHED.contains(participant.calendarState())
                    && participant.eventUrl() != null) {
                targets.add(new Target(participant.getId(), participant.eventUrl(), agenda.calendarUrl(),
                        agendas.credentials(agenda), agenda.hours(), participant.userId()));
            }
        }
        return new Snapshot(interview.uid(), interview.startsAt(), interview.endsAt(), targets);
    }

    private Reading read(Snapshot snapshot, Target target) {
        try {
            Instant from = snapshot.start().minus(AROUND);
            Instant to = snapshot.end().plus(AROUND);
            List<CalDavClient.Resource> resources = caldav.events(target.calendarUrl(), target.credentials(), from, to);
            ICalendars.Event own = null;
            String etag = null;
            List<Interval> busy = new ArrayList<>();
            for (CalDavClient.Resource resource : resources) {
                for (ICalendars.Event event : ICalendars.read(resource.ics(), target.hours().zone(), from, to)) {
                    if (event.uid().equals(snapshot.uid())) {
                        own = event;
                        etag = resource.etag();
                    } else if (event.busy() && event.start().isBefore(snapshot.end())
                            && event.end().isAfter(snapshot.start())) {
                        busy.add(new Interval(event.start(), event.end()));
                    }
                }
            }
            if (own == null) {
                // Déplacé hors de la période lue, ou supprimé.
                Optional<CalDavClient.Resource> resource = caldav.get(target.eventUrl(), target.credentials());
                if (resource.isEmpty()) {
                    return Reading.of(target, CalendarState.DELETED, null);
                }
                etag = resource.get().etag();
                own = ICalendars.read(resource.get().ics(), target.hours().zone(),
                                Instant.EPOCH, snapshot.end().plus(Duration.ofDays(400)))
                        .stream()
                        .filter(e -> e.uid().equals(snapshot.uid()))
                        .findFirst()
                        .orElse(null);
                if (own == null) {
                    return Reading.of(target, CalendarState.DELETED, etag);
                }
            }
            if (own.cancelled()) {
                return Reading.of(target, CalendarState.DELETED, etag);
            }
            if (!own.start().equals(snapshot.start()) || !own.end().equals(snapshot.end())) {
                return new Reading(target, CalendarState.MOVED, etag, own.start(), own.end(), List.of(), null);
            }
            return new Reading(target, busy.isEmpty() ? CalendarState.OK : CalendarState.CONFLICT, etag, null, null,
                    busy, null);
        } catch (CalDavException e) {
            log.warn("Synchronisation impossible : {}", e.getMessage());
            return new Reading(target, CalendarState.ERROR, null, null, null, List.of(), e.getMessage());
        }
    }

    private void apply(UUID interviewId, Snapshot snapshot, List<Reading> readings) {
        Interview interview = interviews.findById(interviewId).orElse(null);
        // Reprogrammé ou annulé pendant la lecture : la prochaine passe comparera le nouvel horaire.
        if (interview == null || interview.status() != InterviewStatus.CONFIRMED
                || !snapshot.start().equals(interview.startsAt())) {
            return;
        }
        Instant now = clock.instant();
        for (Reading reading : readings) {
            InterviewParticipant participant = participants.findById(reading.target().participantId()).orElseThrow();
            agendaRepository.findByUserId(reading.target().userId()).ifPresent(agenda -> {
                if (reading.error() == null) {
                    agenda.synced(now);
                } else {
                    agenda.failed(reading.error());
                }
            });
            if (reading.etag() != null) {
                participant.seen(reading.etag());
            }
            switch (reading.state()) {
                case MOVED -> participant.moved(reading.movedStart(), reading.movedEnd());
                case CONFLICT -> {
                    List<Interval> fresh = reading.conflicts().stream().filter(c -> !participant.ignores(c)).toList();
                    if (fresh.isEmpty()) {
                        participant.state(CalendarState.OK);
                    } else {
                        participant.conflicting(fresh);
                    }
                }
                default -> participant.state(reading.state());
            }
        }
        interview.checked(now);
        report(interview, participants.findByInterviewId(interviewId));
    }

    private void report(Interview interview, List<InterviewParticipant> team) {
        Attention found = attention(team);
        Attention current = interview.attention();
        // Une réponse du candidat reste signalée tant que le recruteur ne l'a pas traitée.
        if (current != null && !CALENDAR_ATTENTIONS.contains(current)) {
            return;
        }
        if (found == current) {
            return;
        }
        interview.flag(found);
        if (found == null) {
            return;
        }
        applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_CHANGED, null,
                Map.of("interviewId", interview.getId().toString(), "reason", found.name()));
        String[] reason = switch (found) {
            case EVENT_MOVED -> new String[] {"Un intervenant a déplacé l'entretien dans son agenda.",
                    "قام أحد المشاركين بنقل المقابلة في مفكرته.", "An interviewer moved the interview in their calendar."};
            case EVENT_DELETED -> new String[] {"Un intervenant a supprimé l'entretien de son agenda.",
                    "حذف أحد المشاركين المقابلة من مفكرته.", "An interviewer removed the interview from their calendar."};
            case CONFLICT -> new String[] {"Un nouvel événement occupe un intervenant pendant l'entretien.",
                    "حدث جديد يشغل أحد المشاركين أثناء المقابلة.", "A new event keeps an interviewer busy during the interview."};
            default -> new String[] {"L'agenda d'un intervenant ne peut plus être vérifié.",
                    "لم يعد من الممكن التحقق من مفكرة أحد المشاركين.", "An interviewer's calendar can no longer be checked."};
        };
        notifier.staffAttention(notifier.context(interview), interview.createdBy(), reason[0], reason[1], reason[2]);
    }

    /** Seuls les intervenants obligatoires engagent l'entretien. */
    static Attention attention(List<InterviewParticipant> team) {
        Set<CalendarState> states = team.stream().filter(InterviewParticipant::mandatory)
                .map(InterviewParticipant::calendarState)
                .collect(java.util.stream.Collectors.toSet());
        if (states.contains(CalendarState.DELETED)) {
            return Attention.EVENT_DELETED;
        }
        if (states.contains(CalendarState.MOVED)) {
            return Attention.EVENT_MOVED;
        }
        if (states.contains(CalendarState.CONFLICT)) {
            return Attention.CONFLICT;
        }
        return states.contains(CalendarState.ERROR) ? Attention.CALENDAR_UNAVAILABLE : null;
    }
}

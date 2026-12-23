package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.caldav.CalDavException;
import ma.talenthub.interviews.caldav.ICalendars;
import ma.talenthub.shared.jobs.JobHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Met les agendas des intervenants à jour : l'événement d'un entretien confirmé y est écrit, celui
 * d'un entretien annulé ou remis à l'étude en est retiré.
 */
@Component
class CalendarPublishJob implements JobHandler {

    static final String TYPE = "interview.publish";

    private static final Logger log = LoggerFactory.getLogger(CalendarPublishJob.class);

    /** @param ics {@code null} : supprimer l'événement */
    private record Action(UUID participantId, String url, CalDavClient.Credentials credentials, String ics) {
    }

    private record Plan(InterviewStatus status, int sequence, List<Action> actions) {
    }

    private record Outcome(UUID participantId, String url, String etag, boolean failed) {
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final AgendaService agendas;
    private final InterviewNotifier notifier;
    private final CalDavClient caldav;
    private final Clock clock;
    private final TransactionTemplate transaction;

    CalendarPublishJob(InterviewRepository interviews, InterviewParticipantRepository participants,
            AgendaService agendas, InterviewNotifier notifier, CalDavClient caldav, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.agendas = agendas;
        this.notifier = notifier;
        this.caldav = caldav;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        UUID id = UUID.fromString(payload.path("interviewId").asString());
        // Si l'entretien change pendant l'écriture (annulation simultanée), on recommence.
        for (int attempt = 0; attempt < 3; attempt++) {
            Plan plan = transaction.execute(status -> plan(id));
            if (plan == null) {
                return;
            }
            List<Outcome> outcomes = plan.actions().stream().map(this::apply).toList();
            boolean stable = Boolean.TRUE.equals(transaction.execute(status -> record(id, plan, outcomes)));
            if (outcomes.stream().anyMatch(Outcome::failed)) {
                throw new IllegalStateException("Agenda injoignable, nouvelle tentative prévue");
            }
            if (stable) {
                return;
            }
        }
    }

    @Override
    public void onFinalFailure(JsonNode payload, Exception error) {
        UUID id = UUID.fromString(payload.path("interviewId").asString());
        transaction.executeWithoutResult(status -> interviews.findById(id).ifPresent(interview -> {
            participants.findByInterviewId(id).stream()
                    .filter(p -> p.calendarState() == CalendarState.PENDING)
                    .forEach(p -> p.state(CalendarState.ERROR));
            if (interview.status() == InterviewStatus.CONFIRMED) {
                interview.flag(Attention.CALENDAR_UNAVAILABLE);
                notifier.staffAttention(notifier.context(interview), interview.createdBy(),
                        "L'événement n'a pas pu être écrit dans l'agenda d'un intervenant.",
                        "تعذرت كتابة الموعد في مفكرة أحد المشاركين.",
                        "The event could not be written to an interviewer's calendar.");
            }
        }));
    }

    private Plan plan(UUID id) {
        Interview interview = interviews.findById(id).orElse(null);
        if (interview == null) {
            return null;
        }
        List<InterviewParticipant> team = participants.findByInterviewId(id);
        Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
        boolean confirmed = interview.status() == InterviewStatus.CONFIRMED
                && interview.endsAt().isAfter(clock.instant());
        InterviewNotifier.Context context = confirmed ? notifier.context(interview) : null;
        List<Action> actions = new ArrayList<>();
        for (InterviewParticipant participant : team) {
            Agenda agenda = calendars.get(participant.userId());
            if (agenda == null || !agenda.connected()) {
                continue;
            }
            // Adresse déterministe : une suppression trouve l'événement même s'il vient d'être écrit.
            String url = agenda.calendarUrl() + "talenthub-" + id + ".ics";
            // À l'écriture, seuls les agendas à mettre à jour : un changement fait par un autre
            // intervenant et pas encore traité ne doit pas être écrasé.
            if (confirmed && participant.calendarState() != CalendarState.PENDING) {
                continue;
            }
            if (confirmed) {
                String ics = ICalendars.write(notifier.calendarEntry(context, interview.startsAt(),
                        interview.endsAt(), false), null, clock.instant());
                actions.add(new Action(participant.getId(), url, agendas.credentials(agenda), ics));
            } else if (interview.status() != InterviewStatus.CONFIRMED) {
                actions.add(new Action(participant.getId(), url, agendas.credentials(agenda), null));
            }
        }
        return new Plan(interview.status(), interview.sequence(), actions);
    }

    private Outcome apply(Action action) {
        try {
            if (action.ics() == null) {
                caldav.delete(action.url(), action.credentials());
                return new Outcome(action.participantId(), null, null, false);
            }
            String etag = caldav.put(action.url(), action.credentials(), action.ics(), null);
            if (etag == null) {
                etag = caldav.get(action.url(), action.credentials()).map(CalDavClient.Resource::etag).orElse(null);
            }
            return new Outcome(action.participantId(), action.url(), etag, false);
        } catch (CalDavException e) {
            log.warn("Écriture d'agenda impossible : {}", e.getMessage());
            return new Outcome(action.participantId(), null, null, true);
        }
    }

    /** @return faux si l'entretien a changé entre-temps */
    private boolean record(UUID id, Plan plan, List<Outcome> outcomes) {
        outcomes.stream().filter(o -> !o.failed())
                .forEach(outcome -> participants.findById(outcome.participantId()).ifPresent(participant -> {
                    if (outcome.url() == null) {
                        participant.forget();
                        participant.state(CalendarState.NONE);
                    } else {
                        participant.written(outcome.url(), outcome.etag());
                    }
                }));
        Interview interview = interviews.findById(id).orElseThrow();
        return interview.status() == plan.status() && interview.sequence() == plan.sequence();
    }
}

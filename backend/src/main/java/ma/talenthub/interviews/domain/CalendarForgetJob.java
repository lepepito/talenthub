package ma.talenthub.interviews.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.caldav.CalDavException;
import ma.talenthub.shared.jobs.JobHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/**
 * Retire des agendas les événements d'un entretien dont le candidat a été effacé : ils portent son
 * nom. Les intervenants dont l'agenda ne peut plus être joint sont priés de le faire eux-mêmes.
 */
@Component
class CalendarForgetJob implements JobHandler {

    static final String TYPE = "interview.forget";

    private static final Logger log = LoggerFactory.getLogger(CalendarForgetJob.class);

    private record Target(UUID participantId, String url, CalDavClient.Credentials credentials) {
    }

    private record Plan(List<Target> targets, List<UUID> unreachable) {
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final AgendaService agendas;
    private final InterviewNotifier notifier;
    private final CalDavClient caldav;
    private final TransactionTemplate transaction;

    CalendarForgetJob(InterviewRepository interviews, InterviewParticipantRepository participants,
            AgendaService agendas, InterviewNotifier notifier, CalDavClient caldav,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.agendas = agendas;
        this.notifier = notifier;
        this.caldav = caldav;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        UUID id = UUID.fromString(payload.path("interviewId").asString());
        Plan plan = transaction.execute(status -> plan(id));
        if (plan == null) {
            return;
        }
        List<UUID> removed = new ArrayList<>();
        boolean failed = false;
        for (Target target : plan.targets()) {
            try {
                caldav.delete(target.url(), target.credentials());
                removed.add(target.participantId());
            } catch (CalDavException e) {
                log.warn("Retrait d'un événement impossible : {}", e.getMessage());
                failed = true;
            }
        }
        transaction.executeWithoutResult(status -> {
            participants.findAllById(removed).forEach(InterviewParticipant::forget);
            warn(id, plan.unreachable());
        });
        if (failed) {
            throw new IllegalStateException("Agenda injoignable, nouvelle tentative prévue");
        }
    }

    @Override
    public int maxAttempts() {
        return 10;
    }

    @Override
    public void onFinalFailure(JsonNode payload, Exception error) {
        UUID id = UUID.fromString(payload.path("interviewId").asString());
        transaction.executeWithoutResult(status -> warn(id, participants.findByInterviewId(id).stream()
                .filter(p -> p.eventUrl() != null)
                .map(InterviewParticipant::getId)
                .toList()));
    }

    private Plan plan(UUID id) {
        if (interviews.findById(id).isEmpty()) {
            return null;
        }
        List<InterviewParticipant> team = participants.findByInterviewId(id);
        Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
        List<Target> targets = new ArrayList<>();
        List<UUID> unreachable = new ArrayList<>();
        for (InterviewParticipant participant : team) {
            Agenda agenda = calendars.get(participant.userId());
            if (agenda != null && agenda.connected()) {
                String url = participant.eventUrl() != null
                        ? participant.eventUrl() : agenda.calendarUrl() + "talenthub-" + id + ".ics";
                targets.add(new Target(participant.getId(), url, agendas.credentials(agenda)));
            } else if (participant.eventUrl() != null) {
                unreachable.add(participant.getId());
            }
        }
        return new Plan(targets, unreachable);
    }

    /** Demande à ces intervenants de supprimer eux-mêmes l'événement, une seule fois. */
    private void warn(UUID id, List<UUID> participantIds) {
        if (participantIds.isEmpty()) {
            return;
        }
        List<InterviewParticipant> list = participants.findAllById(participantIds);
        interviews.findById(id).ifPresent(interview -> notifier.staffCalendarCleanup(notifier.context(interview),
                list.stream().map(InterviewParticipant::userId).toList(), interview.startsAt()));
        list.forEach(InterviewParticipant::forget);
    }
}

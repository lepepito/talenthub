package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.caldav.CalDavException;
import ma.talenthub.interviews.caldav.ICalendars;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Qui est occupé, et quand : agendas externes, entretiens confirmés et, pour les propositions,
 * créneaux déjà proposés à d'autres candidats.
 */
@Component
class Availability {

    private static final Logger log = LoggerFactory.getLogger(Availability.class);

    /** @param reachable faux quand l'agenda relié n'a pas pu être lu : la personne n'est pas vérifiable */
    record Person(UUID userId, WorkHours hours, boolean connected, boolean reachable, List<Interval> busy) {
    }

    private record Source(UUID userId, String url, CalDavClient.Credentials credentials, WorkHours hours) {
    }

    private final AgendaRepository agendas;
    private final AgendaService agendaService;
    private final InterviewParticipantRepository participants;
    private final InterviewSlotRepository slots;
    private final CalDavClient caldav;
    private final Clock clock;
    private final TransactionTemplate transaction;

    Availability(AgendaRepository agendas, AgendaService agendaService, InterviewParticipantRepository participants,
            InterviewSlotRepository slots, CalDavClient caldav, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.agendas = agendas;
        this.agendaService = agendaService;
        this.participants = participants;
        this.slots = slots;
        this.caldav = caldav;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * À appeler hors transaction : les agendas sont interrogés en parallèle.
     *
     * @param except entretien en cours de planification, dont les événements ne comptent pas
     * @param holds  compter aussi les créneaux proposés à d'autres et pas encore choisis
     */
    Map<UUID, Person> read(Collection<UUID> userIds, Instant from, Instant to, Interview except, boolean holds) {
        UUID exceptId = except == null ? null : except.getId();
        String ownUid = except == null ? null : except.uid();
        Map<UUID, Person> people = new LinkedHashMap<>();
        List<Source> sources = new ArrayList<>();
        transaction.executeWithoutResult(status -> {
            Map<UUID, Agenda> byUser = agendaService.byUser(userIds);
            WorkHours defaults = agendaService.defaults();
            for (UUID userId : userIds) {
                Agenda agenda = byUser.get(userId);
                WorkHours hours = agenda == null ? defaults : agenda.hours();
                boolean connected = agenda != null && agenda.connected();
                List<Interval> busy = new ArrayList<>();
                if (holds) {
                    slots.findHeld(userId, from, to, exceptId)
                            .forEach(s -> busy.add(new Interval(s.startsAt(), s.endsAt())));
                }
                people.put(userId, new Person(userId, hours, connected, true, busy));
                if (connected) {
                    sources.add(new Source(userId, agenda.calendarUrl(), agendaService.credentials(agenda), hours));
                }
            }
            participants.findBooked(userIds, from, to).stream()
                    .filter(p -> !p.interviewId().equals(exceptId))
                    .forEach(p -> people.get(p.userId()).busy().add(booked(p)));
        });

        Map<UUID, String> failures = new LinkedHashMap<>();
        try (var executor = Executors.newThreadPerTaskExecutor(Thread.ofPlatform().name("agenda-", 0).factory())) {
            Map<UUID, Future<List<Interval>>> readings = new LinkedHashMap<>();
            sources.forEach(source -> readings.put(source.userId(),
                    executor.submit(() -> busy(source, from, to, ownUid))));
            readings.forEach((userId, reading) -> {
                try {
                    people.get(userId).busy().addAll(reading.get());
                } catch (ExecutionException e) {
                    String reason = e.getCause() instanceof CalDavException caldavError ? caldavError.getMessage()
                            : "Lecture de l'agenda impossible";
                    log.warn("Agenda illisible : {}", e.getCause().toString());
                    failures.put(userId, reason);
                    Person person = people.get(userId);
                    people.put(userId, new Person(userId, person.hours(), true, false, person.busy()));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            });
        }
        if (!sources.isEmpty()) {
            record(sources.stream().map(Source::userId).toList(), failures);
        }
        return people;
    }

    private static Interval booked(InterviewParticipant participant) {
        return new Interval(participant.bookedFrom(), participant.bookedTo());
    }

    private List<Interval> busy(Source source, Instant from, Instant to, String ownUid) {
        return caldav.events(source.url(), source.credentials(), from, to).stream()
                .flatMap(resource -> ICalendars.read(resource.ics(), source.hours().zone(), from, to).stream())
                .filter(event -> event.busy() && !event.uid().equals(ownUid))
                .map(event -> new Interval(event.start(), event.end()))
                .toList();
    }

    /** Note sur chaque agenda s'il a pu être lu, pour que la personne voie un identifiant expiré. */
    private void record(List<UUID> userIds, Map<UUID, String> failures) {
        Instant now = clock.instant();
        transaction.executeWithoutResult(status -> agendas.findByUserIdIn(userIds).forEach(agenda -> {
            String error = failures.get(agenda.userId());
            if (error == null) {
                agenda.synced(now);
            } else {
                agenda.failed(error);
            }
        }));
    }
}

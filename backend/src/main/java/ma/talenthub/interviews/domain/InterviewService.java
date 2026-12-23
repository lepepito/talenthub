package ma.talenthub.interviews.domain;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.InterviewMode;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.SlotStatus;
import ma.talenthub.interviews.caldav.CalendarProperties;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Planification par l'équipe de recrutement (D1) : créneaux libres d'après les agendas, propositions,
 * confirmation, reprogrammation, annulation, et réponse aux changements faits dans les agendas.
 */
@Service
public class InterviewService {

    /** Préavis minimal d'un créneau proposé. */
    private static final String NEW_TIME_BUSY = "interview.new_time_busy";
    private static final Duration MIN_NOTICE = Duration.ofHours(2);
    private static final int MAX_SLOTS = 12;

    public record Member(UUID userId, boolean mandatory) {
    }

    /** @param replacing entretien dont on change les créneaux : les siens ne bloquent personne */
    public record SuggestRequest(List<Member> participants, int durationMinutes, LocalDate from, Integer days,
            UUID replacing) {
    }

    public record ScheduleRequest(List<Member> participants, InterviewMode mode, String location,
            int durationMinutes, String note, List<Instant> slots) {
    }

    /** @param recommended proposé d'office : réparti sur plusieurs jours */
    public record FreeSlot(Instant start, Instant end, boolean recommended, int optionalFree) {
    }

    public record CalendarCheck(UUID userId, String name, boolean connected, boolean reachable) {
    }

    public record Suggestions(String timeZone, List<FreeSlot> slots, List<CalendarCheck> calendars) {
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final InterviewSlotRepository slots;
    private final Availability availability;
    private final AgendaService agendas;
    private final Booking booking;
    private final CalendarSync sync;
    private final InterviewViews views;
    private final InterviewNotifier notifier;
    private final Applications applications;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final CompanyDirectory companies;
    private final CalendarProperties calendarProperties;
    private final JobQueue jobs;
    private final AuditTrail audit;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();

    InterviewService(InterviewRepository interviews, InterviewParticipantRepository participants,
            InterviewSlotRepository slots, Availability availability, AgendaService agendas, Booking booking,
            CalendarSync sync, InterviewViews views, InterviewNotifier notifier, Applications applications,
            OfferCatalog offers, UserDirectory users, CompanyDirectory companies,
            CalendarProperties calendarProperties, JobQueue jobs, AuditTrail audit, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.slots = slots;
        this.availability = availability;
        this.agendas = agendas;
        this.booking = booking;
        this.sync = sync;
        this.views = views;
        this.notifier = notifier;
        this.applications = applications;
        this.offers = offers;
        this.users = users;
        this.companies = companies;
        this.calendarProperties = calendarProperties;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    // --- Consultation ---

    public List<InterviewViews.Item> forApplication(UUID applicationId, CurrentUser user) {
        return transaction.execute(status -> {
            applications.requireVisible(applicationId, user);
            return views.of(interviews.findByApplicationIdOrderByCreatedAtDesc(applicationId));
        });
    }

    /** Entretiens à venir et créneaux en attente, pour la page des entretiens. */
    public List<InterviewViews.Item> pending(CurrentUser user) {
        return transaction.execute(status -> {
            List<InterviewViews.Item> items = views.of(interviews.findPending(clock.instant()));
            if (user.role() != Role.HIRING_MANAGER) {
                return items;
            }
            // Un responsable voit les entretiens de ses offres et ceux auxquels il participe.
            Map<UUID, UUID> managers = offers.byIds(items.stream().map(InterviewViews.Item::offerId).distinct().toList())
                    .values().stream()
                    .filter(o -> o.managerId() != null)
                    .collect(Collectors.toMap(o -> o.id(), o -> o.managerId()));
            return items.stream()
                    .filter(i -> user.userId().equals(managers.get(i.offerId()))
                            || i.participants().stream().anyMatch(p -> p.userId().equals(user.userId())))
                    .toList();
        });
    }

    public InterviewViews.Item view(UUID id, CurrentUser user) {
        return transaction.execute(status -> {
            Interview interview = require(id);
            if (participants.findByInterviewId(id).stream().noneMatch(p -> p.userId().equals(user.userId()))) {
                applications.requireVisible(interview.applicationId(), user);
            }
            return views.of(List.of(interview)).getFirst();
        });
    }

    // --- Planification ---

    public Suggestions suggest(UUID applicationId, SuggestRequest request, CurrentUser user) {
        int duration = checkDuration(request.durationMinutes());
        record Setup(List<Member> team, ZoneId zone, Map<UUID, UserView> names, Interview replacing) {
        }
        Setup setup = transaction.execute(status -> {
            applications.requireVisible(applicationId, user);
            List<Member> team = checkTeam(request.participants());
            Interview replacing = request.replacing() == null ? null : requireOpen(request.replacing());
            if (replacing != null && !replacing.applicationId().equals(applicationId)) {
                throw ApiException.notFound("interview.not_found", "Entretien introuvable");
            }
            return new Setup(team, ZoneId.of(companies.get(TenantContext.require()).timezone()),
                    users.byIds(team.stream().map(Member::userId).toList()), replacing);
        });
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, setup.zone());
        LocalDate first = request.from() == null || request.from().isBefore(today) ? today : request.from();
        int days = request.days() == null ? 14 : Math.clamp(request.days(), 1, 31);
        Instant earliest = now.plus(MIN_NOTICE);
        Instant from = first.atStartOfDay(setup.zone()).toInstant();
        if (from.isBefore(earliest)) {
            from = earliest;
        }
        Instant to = first.plusDays(days).atStartOfDay(setup.zone()).toInstant();

        Map<UUID, Availability.Person> read = availability.read(setup.team().stream().map(Member::userId).toList(),
                from, to, setup.replacing(), true);
        List<CalendarCheck> checks = setup.team().stream().map(m -> {
            Availability.Person person = read.get(m.userId());
            return new CalendarCheck(m.userId(), setup.names().get(m.userId()).fullName(), person.connected(),
                    person.reachable());
        }).toList();
        // Sans pouvoir vérifier un intervenant obligatoire, on ne propose rien.
        boolean verifiable = setup.team().stream().filter(Member::mandatory)
                .allMatch(m -> read.get(m.userId()).reachable());
        if (!verifiable) {
            return new Suggestions(setup.zone().getId(), List.of(), checks);
        }
        List<SlotFinder.Person> people = setup.team().stream()
                .map(m -> new SlotFinder.Person(read.get(m.userId()).hours(), read.get(m.userId()).busy(),
                        m.mandatory()))
                .toList();
        List<SlotFinder.Slot> free = SlotFinder.free(people, Duration.ofMinutes(duration), from, to);
        Set<Instant> recommended = SlotFinder.spread(free, 5, setup.zone()).stream()
                .map(SlotFinder.Slot::start)
                .collect(Collectors.toSet());
        return new Suggestions(setup.zone().getId(), free.stream()
                .map(s -> new FreeSlot(s.start(), s.end(), recommended.contains(s.start()), s.optionalFree()))
                .toList(), checks);
    }

    public InterviewViews.Item schedule(UUID applicationId, ScheduleRequest request, CurrentUser user) {
        int duration = checkDuration(request.durationMinutes());
        if (request.mode() == null) {
            throw ApiException.badRequest("interview.mode", "Choisissez la forme de l'entretien");
        }
        String note = blankToNull(request.note(), 1000);
        List<Instant> starts = checkSlots(request.slots());
        List<Member> team = transaction.execute(status -> {
            ApplicationRef application = applications.requireVisible(applicationId, user);
            requireActive(application);
            return checkTeam(request.participants());
        });
        checkFree(team, starts, duration, null);

        String location = location(request.mode(), request.location());
        UUID id = transaction.execute(status -> {
            ApplicationRef application = applications.requireVisible(applicationId, user);
            requireActive(application);
            Interview interview = interviews.save(new Interview(applicationId, application.stageId(), request.mode(),
                    location, duration, note, user.userId()));
            team.forEach(m -> participants.save(new InterviewParticipant(interview.getId(), m.userId(),
                    m.mandatory())));
            List<InterviewSlot> offered = saveSlots(interview, starts);
            applications.recordActivity(applicationId, Activity.INTERVIEW_PROPOSED, user.userId(),
                    Map.of("interviewId", interview.getId().toString(), "slots", String.valueOf(offered.size())));
            audit.record("interview.proposed", "interview", interview.getId());
            notifier.proposed(notifier.context(interview), offered, null, user.userId());
            return interview.getId();
        });
        return view(id, user);
    }

    /** Nouveaux créneaux : aucun ne convenait, ou l'horaire confirmé doit changer. */
    public InterviewViews.Item proposeAgain(UUID id, List<Instant> requested, String note, CurrentUser user) {
        List<Instant> starts = checkSlots(requested);
        record Setup(List<Member> team, int duration, Interview interview) {
        }
        Setup setup = transaction.execute(status -> {
            Interview interview = requireOpen(id);
            applications.requireVisible(interview.applicationId(), user);
            return new Setup(participants.findByInterviewId(id).stream()
                    .map(p -> new Member(p.userId(), p.mandatory())).toList(), interview.durationMinutes(), interview);
        });
        checkFree(setup.team(), starts, setup.duration(), setup.interview());
        transaction.executeWithoutResult(status -> {
            Interview interview = requireOpen(id);
            boolean wasConfirmed = interview.status() == InterviewStatus.CONFIRMED;
            Instant previous = interview.startsAt();
            participants.findByInterviewId(id).forEach(InterviewParticipant::release);
            interview.proposeAgain();
            if (note != null) {
                interview.note(blankToNull(note, 1000));
            }
            slots.findByInterviewIdOrderByStartsAt(id).stream()
                    .filter(s -> s.status() == SlotStatus.OFFERED || s.status() == SlotStatus.CHOSEN)
                    .forEach(s -> s.status(SlotStatus.DISCARDED));
            List<InterviewSlot> offered = saveSlots(interview, starts);
            applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_CHANGED, user.userId(),
                    Map.of("interviewId", id.toString(), "reason", "PROPOSED_AGAIN"));
            audit.record("interview.proposed_again", "interview", id);
            if (wasConfirmed) {
                jobs.enqueue(CalendarPublishJob.TYPE, Map.of("interviewId", id.toString()));
            }
            notifier.proposed(notifier.context(interview), offered, wasConfirmed ? previous : null, user.userId());
        });
        return view(id, user);
    }

    /** Le recruteur confirme à la place du candidat (accord donné au téléphone, par exemple). */
    public InterviewViews.Item confirm(UUID id, UUID slotId, CurrentUser user) {
        transaction.executeWithoutResult(status ->
                applications.requireVisible(require(id).applicationId(), user));
        booking.confirm(id, slotId, user.userId(), null);
        return view(id, user);
    }

    public InterviewViews.Item cancel(UUID id, boolean notifyCandidate, CurrentUser user) {
        transaction.executeWithoutResult(status -> {
            Interview interview = require(id);
            applications.requireVisible(interview.applicationId(), user);
            cancel(interview, notifyCandidate, user.userId());
        });
        return view(id, user);
    }

    /** Dans la transaction en cours. */
    void cancel(Interview interview, boolean notifyCandidate, UUID actorId) {
        if (interview.status() == InterviewStatus.CANCELLED) {
            return;
        }
        boolean wasConfirmed = interview.status() == InterviewStatus.CONFIRMED;
        Instant previous = wasConfirmed ? interview.startsAt() : null;
        List<InterviewParticipant> team = close(interview, actorId);
        InterviewNotifier.Context context = notifier.context(interview);
        if (notifyCandidate) {
            notifier.cancelled(context, previous, actorId);
        }
        if (wasConfirmed) {
            jobs.enqueue(CalendarPublishJob.TYPE, Map.of("interviewId", interview.getId().toString()));
            Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
            List<UUID> withoutCalendar = team.stream().map(InterviewParticipant::userId)
                    .filter(u -> calendars.get(u) == null || !calendars.get(u).connected())
                    .toList();
            notifier.staffCancelled(context, InterviewNotifier.distinct(interview.createdBy(), withoutCalendar)
                    .stream().filter(u -> !u.equals(actorId)).toList(), withoutCalendar, previous);
        }
    }

    /**
     * Annulation à l'effacement des données du candidat : il ne reçoit rien, et l'équipe d'un
     * rendez-vous confirmé est prévenue sans qu'il soit nommé. Dans la transaction en cours.
     */
    void cancelForErasure(Interview interview, UUID actorId) {
        if (interview.status() == InterviewStatus.CANCELLED) {
            return;
        }
        boolean wasConfirmed = interview.status() == InterviewStatus.CONFIRMED;
        Instant previous = interview.startsAt();
        List<InterviewParticipant> team = close(interview, actorId);
        if (wasConfirmed) {
            jobs.enqueue(CalendarPublishJob.TYPE, Map.of("interviewId", interview.getId().toString()));
            List<UUID> members = team.stream().map(InterviewParticipant::userId).toList();
            Map<UUID, Agenda> calendars = agendas.byUser(members);
            List<UUID> withoutCalendar = members.stream()
                    .filter(u -> calendars.get(u) == null || !calendars.get(u).connected())
                    .toList();
            notifier.staffErased(notifier.context(interview), InterviewNotifier.distinct(interview.createdBy(), members)
                    .stream().filter(u -> !u.equals(actorId)).toList(), withoutCalendar, previous);
        }
    }

    /** Libère les intervenants et les créneaux, et note l'annulation. */
    private List<InterviewParticipant> close(Interview interview, UUID actorId) {
        List<InterviewParticipant> team = participants.findByInterviewId(interview.getId());
        team.forEach(InterviewParticipant::release);
        interview.cancel(clock.instant());
        slots.findByInterviewIdOrderByStartsAt(interview.getId()).stream()
                .filter(s -> s.status() == SlotStatus.OFFERED)
                .forEach(s -> s.status(SlotStatus.DISCARDED));
        applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_CANCELLED, actorId,
                Map.of("interviewId", interview.getId().toString()));
        audit.record("interview.cancelled", "interview", interview.getId());
        return team;
    }

    /** Suit le nouvel horaire choisi par un intervenant dans son agenda, si tout le monde est libre. */
    public InterviewViews.Item acceptChange(UUID id, UUID participantUserId, CurrentUser user) {
        record Move(Interview interview, Instant start, Instant end, List<UUID> mandatory) {
        }
        Move move = transaction.execute(status -> {
            Interview interview = requireConfirmed(id);
            applications.requireVisible(interview.applicationId(), user);
            List<InterviewParticipant> team = participants.findByInterviewId(id);
            InterviewParticipant moved = team.stream()
                    .filter(p -> p.userId().equals(participantUserId) && p.calendarState() == CalendarState.MOVED)
                    .findFirst()
                    .orElseThrow(() -> ApiException.conflict("interview.not_moved",
                            "Cet intervenant n'a pas déplacé l'entretien"));
            return new Move(interview, moved.observedStart(), moved.observedEnd(), team.stream()
                    .filter(InterviewParticipant::mandatory).map(InterviewParticipant::userId).toList());
        });
        if (!move.start().isAfter(clock.instant())) {
            throw ApiException.conflict("interview.slot_past", "Ce créneau est passé");
        }
        checkDuration((int) Duration.between(move.start(), move.end()).toMinutes());
        Map<UUID, Availability.Person> read = availability.read(move.mandatory(), move.start(), move.end(),
                move.interview(), false);
        requireFree(read, move.mandatory(), move.start(), move.end(), NEW_TIME_BUSY);

        try {
            transaction.executeWithoutResult(status -> {
                Interview interview = requireConfirmed(id);
                interview.reschedule(move.start(), move.end());
                List<InterviewParticipant> team = participants.findByInterviewId(id);
                Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
                team.forEach(p -> {
                    p.book(move.start(), move.end());
                    if (calendars.get(p.userId()) != null && calendars.get(p.userId()).connected()) {
                        p.toWrite();
                    }
                });
                participants.flush();
                applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_CHANGED, user.userId(),
                        Map.of("interviewId", id.toString(), "startsAt", move.start().toString()));
                audit.record("interview.rescheduled", "interview", id);
                booking.announce(interview, team, calendars, user.userId());
            });
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict(NEW_TIME_BUSY, "Ce nouvel horaire vient d'être pris");
        }
        return view(id, user);
    }

    /**
     * Garde l'horaire prévu : les événements sont réécrits dans les agendas où ils ont été déplacés ou
     * supprimés, et les chevauchements signalés sont acceptés.
     */
    public InterviewViews.Item keep(UUID id, CurrentUser user) {
        transaction.executeWithoutResult(status -> {
            Interview interview = requireConfirmed(id);
            applications.requireVisible(interview.applicationId(), user);
            boolean rewrite = false;
            List<InterviewParticipant> team = participants.findByInterviewId(id);
            Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
            for (InterviewParticipant participant : team) {
                Agenda agenda = calendars.get(participant.userId());
                switch (participant.calendarState()) {
                    case CONFLICT -> participant.ignoreConflicts();
                    case MOVED, DELETED, ERROR -> {
                        if (agenda != null && agenda.connected()) {
                            participant.toWrite();
                            rewrite = true;
                        } else {
                            participant.state(CalendarState.NONE);
                        }
                    }
                    default -> {
                    }
                }
            }
            interview.flag(null);
            audit.record("interview.kept", "interview", id);
            if (rewrite) {
                jobs.enqueue(CalendarPublishJob.TYPE, Map.of("interviewId", id.toString()));
            }
        });
        return view(id, user);
    }

    public InterviewViews.Item synchronise(UUID id, CurrentUser user) {
        transaction.executeWithoutResult(status ->
                applications.requireVisible(require(id).applicationId(), user));
        sync.sync(id);
        return view(id, user);
    }

    // --- Contrôles ---

    private List<InterviewSlot> saveSlots(Interview interview, List<Instant> starts) {
        Duration duration = Duration.ofMinutes(interview.durationMinutes());
        return starts.stream()
                .map(start -> slots.save(new InterviewSlot(interview.getId(), start, start.plus(duration))))
                .toList();
    }

    private void checkFree(List<Member> team, List<Instant> starts, int duration, Interview except) {
        Duration length = Duration.ofMinutes(duration);
        List<UUID> mandatory = team.stream().filter(Member::mandatory).map(Member::userId).toList();
        Map<UUID, Availability.Person> read = availability.read(mandatory, starts.getFirst(),
                starts.getLast().plus(length), except, true);
        starts.forEach(start -> requireFree(read, mandatory, start, start.plus(length), "interview.slot_taken"));
    }

    private void requireFree(Map<UUID, Availability.Person> read, Collection<UUID> mandatory, Instant start,
            Instant end, String busyCode) {
        for (UUID userId : mandatory) {
            Availability.Person person = read.get(userId);
            if (!person.reachable()) {
                throw ApiException.conflict("interview.calendar_unavailable",
                        "L'agenda d'un intervenant ne peut pas être vérifié");
            }
            if (person.busy().stream().anyMatch(b -> b.overlaps(start, end))) {
                throw ApiException.conflict(busyCode, "Un intervenant n'est pas libre à " + start);
            }
        }
    }

    private List<Instant> checkSlots(List<Instant> requested) {
        if (requested == null || requested.isEmpty()) {
            throw ApiException.badRequest("interview.no_slot", "Choisissez au moins un créneau");
        }
        List<Instant> starts = requested.stream().distinct().sorted().toList();
        if (starts.size() > MAX_SLOTS) {
            throw ApiException.badRequest("interview.too_many_slots", "Proposez " + MAX_SLOTS + " créneaux au plus");
        }
        if (!starts.getFirst().isAfter(clock.instant())) {
            throw ApiException.badRequest("interview.slot_past", "Un créneau est passé");
        }
        return starts;
    }

    private static int checkDuration(int minutes) {
        if (minutes < 15 || minutes > 480) {
            throw ApiException.badRequest("interview.duration", "La durée va de 15 minutes à 8 heures");
        }
        return minutes;
    }

    private List<Member> checkTeam(List<Member> requested) {
        if (requested == null || requested.isEmpty()) {
            throw ApiException.badRequest("interview.no_participant", "Choisissez au moins un intervenant");
        }
        Map<UUID, Member> team = new LinkedHashMap<>();
        requested.forEach(m -> team.put(m.userId(), m));
        if (team.size() > 8 || team.values().stream().noneMatch(Member::mandatory)) {
            throw ApiException.badRequest("interview.participants",
                    "Entre un et huit intervenants, dont au moins un obligatoire");
        }
        Map<UUID, UserView> found = users.byIds(team.keySet());
        if (team.keySet().stream().anyMatch(id -> found.get(id) == null || !found.get(id).active())) {
            throw ApiException.badRequest("interview.participants", "Intervenant inconnu ou désactivé");
        }
        return new ArrayList<>(team.values());
    }

    private String location(InterviewMode mode, String requested) {
        String value = blankToNull(requested, 500);
        return switch (mode) {
            case PHONE -> null;
            case VIDEO -> value != null ? value : videoRoom();
            case ONSITE -> {
                if (value == null) {
                    throw ApiException.badRequest("interview.location", "Indiquez l'adresse de l'entretien");
                }
                yield value;
            }
        };
    }

    /** Salle au nom imprévisible : seules les personnes invitées en connaissent l'adresse. */
    private String videoRoom() {
        byte[] bytes = new byte[12];
        random.nextBytes(bytes);
        return calendarProperties.videoBaseUrl().replaceAll("/+$", "") + "/talenthub-" + HexFormat.of().formatHex(bytes);
    }

    private static String blankToNull(String text, int max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.strip();
        if (value.length() > max) {
            throw ApiException.badRequest("interview.too_long", "Texte trop long");
        }
        return value;
    }

    private static void requireActive(ApplicationRef application) {
        if (application.status() != ApplicationStatus.ACTIVE) {
            throw ApiException.conflict("application.closed", "Cette candidature n'est plus en cours");
        }
    }

    private Interview require(UUID id) {
        return interviews.findById(id)
                .orElseThrow(() -> ApiException.notFound("interview.not_found", "Entretien introuvable"));
    }

    private Interview requireOpen(UUID id) {
        Interview interview = require(id);
        if (interview.status() == InterviewStatus.CANCELLED) {
            throw ApiException.conflict("interview.cancelled", "Cet entretien est annulé");
        }
        return interview;
    }

    private Interview requireConfirmed(UUID id) {
        Interview interview = require(id);
        if (interview.status() != InterviewStatus.CONFIRMED) {
            throw ApiException.conflict("interview.not_confirmed", "Cet entretien n'est pas confirmé");
        }
        return interview;
    }
}

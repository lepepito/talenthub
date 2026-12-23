package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.Applications;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.SlotStatus;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.web.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Confirmation d'un créneau. Au moment de confirmer, les agendas de tous les intervenants
 * obligatoires sont relus (§6 du cahier des charges) ; la base refuse en plus toute double
 * réservation, même entre deux candidats qui confirment à la même seconde.
 */
@Component
class Booking {

    static final Duration REMINDER_DELAY = Duration.ofHours(24);

    private record Request(Interview interview, InterviewSlot slot, List<UUID> mandatory) {
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final InterviewSlotRepository slots;
    private final AgendaService agendas;
    private final Availability availability;
    private final Applications applications;
    private final InterviewNotifier notifier;
    private final JobQueue jobs;
    private final AuditTrail audit;
    private final Clock clock;
    private final TransactionTemplate transaction;

    Booking(InterviewRepository interviews, InterviewParticipantRepository participants,
            InterviewSlotRepository slots, AgendaService agendas, Availability availability,
            Applications applications, InterviewNotifier notifier, JobQueue jobs, AuditTrail audit, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.slots = slots;
        this.agendas = agendas;
        this.availability = availability;
        this.applications = applications;
        this.notifier = notifier;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /**
     * À appeler hors transaction.
     *
     * @param actorId       recruteur, ou {@code null} quand c'est le candidat
     * @param candidateZone fuseau du navigateur du candidat, ou {@code null}
     */
    void confirm(UUID interviewId, UUID slotId, UUID actorId, String candidateZone) {
        Request request = transaction.execute(status -> {
            Interview interview = open(interviewId);
            InterviewSlot slot = slots.findById(slotId)
                    .filter(s -> s.interviewId().equals(interviewId) && s.status() == SlotStatus.OFFERED)
                    .orElseThrow(Booking::taken);
            if (!slot.startsAt().isAfter(clock.instant())) {
                throw ApiException.conflict("interview.slot_past", "Ce créneau est passé");
            }
            return new Request(interview, slot, participants.findByInterviewId(interviewId).stream()
                    .filter(InterviewParticipant::mandatory)
                    .map(InterviewParticipant::userId)
                    .toList());
        });
        Instant start = request.slot().startsAt();
        Instant end = request.slot().endsAt();
        Map<UUID, Availability.Person> people = availability.read(request.mandatory(), start, end,
                request.interview(), false);

        if (people.values().stream().anyMatch(p -> !p.reachable())) {
            flag(interviewId, Attention.CALENDAR_UNAVAILABLE,
                    "Un créneau a été choisi, mais l'agenda d'un intervenant n'a pas pu être vérifié.",
                    "تم اختيار موعد لكن تعذر التحقق من مفكرة أحد المشاركين.",
                    "A time was picked but an interviewer's calendar could not be checked.");
            throw ApiException.conflict("interview.calendar_unavailable",
                    "La disponibilité n'a pas pu être vérifiée. Nous revenons vers vous rapidement.");
        }
        if (people.values().stream().anyMatch(p -> p.busy().stream().anyMatch(b -> b.overlaps(start, end)))) {
            unavailable(interviewId, slotId);
            throw taken();
        }
        try {
            transaction.executeWithoutResult(status -> book(interviewId, slotId, actorId, candidateZone));
        } catch (DataIntegrityViolationException e) {
            // Réservé entre la vérification et l'écriture.
            unavailable(interviewId, slotId);
            throw taken();
        }
    }

    private void book(UUID interviewId, UUID slotId, UUID actorId, String candidateZone) {
        Interview interview = open(interviewId);
        InterviewSlot chosen = slots.findById(slotId).filter(s -> s.status() == SlotStatus.OFFERED)
                .orElseThrow(Booking::taken);
        interview.confirm(chosen.startsAt(), chosen.endsAt(), clock.instant());
        if (candidateZone != null) {
            interview.candidateTimeZone(candidateZone);
        }
        slots.findByInterviewIdOrderByStartsAt(interviewId).stream()
                .filter(s -> s.status() == SlotStatus.OFFERED)
                .forEach(s -> s.status(s.getId().equals(slotId) ? SlotStatus.CHOSEN : SlotStatus.DISCARDED));
        List<InterviewParticipant> team = participants.findByInterviewId(interviewId);
        Map<UUID, Agenda> calendars = agendas.byUser(team.stream().map(InterviewParticipant::userId).toList());
        team.forEach(p -> {
            p.book(interview.startsAt(), interview.endsAt());
            if (connected(calendars, p.userId())) {
                p.toWrite();
            } else {
                p.state(CalendarState.NONE);
            }
        });
        participants.flush();

        applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_CONFIRMED, actorId,
                Map.of("interviewId", interviewId.toString(), "startsAt", interview.startsAt().toString()));
        audit.record("interview.confirmed", "interview", interviewId);
        announce(interview, team, calendars, actorId);
    }

    /** Événements d'agenda, rappel et messages, après une confirmation ou un nouvel horaire. */
    void announce(Interview interview, List<InterviewParticipant> team, Map<UUID, Agenda> calendars, UUID actorId) {
        jobs.enqueue(CalendarPublishJob.TYPE, Map.of("interviewId", interview.getId().toString()));
        Instant reminderAt = interview.startsAt().minus(REMINDER_DELAY);
        if (reminderAt.isAfter(clock.instant())) {
            jobs.enqueue(ReminderJob.TYPE, Map.of("interviewId", interview.getId().toString(), "startsAt",
                    interview.startsAt().toString()), reminderAt);
        }
        InterviewNotifier.Context context = notifier.context(interview);
        notifier.confirmed(context, actorId);
        List<UUID> withoutCalendar = team.stream().map(InterviewParticipant::userId)
                .filter(id -> !connected(calendars, id))
                .toList();
        List<UUID> recipients = InterviewNotifier.distinct(interview.createdBy(), withoutCalendar).stream()
                .filter(id -> !id.equals(actorId))
                .toList();
        notifier.staffConfirmed(context, recipients, withoutCalendar);
    }

    private static boolean connected(Map<UUID, Agenda> calendars, UUID userId) {
        Agenda agenda = calendars.get(userId);
        return agenda != null && agenda.connected();
    }

    private Interview open(UUID interviewId) {
        Interview interview = interviews.findById(interviewId).orElseThrow(Booking::notFound);
        if (interview.status() != InterviewStatus.PROPOSED) {
            throw ApiException.conflict("interview.not_open", "Cet entretien n'attend plus de choix de créneau");
        }
        return interview;
    }

    /** Le créneau choisi n'est plus libre : il est retiré, et le recruteur prévenu. */
    private void unavailable(UUID interviewId, UUID slotId) {
        transaction.executeWithoutResult(status -> {
            slots.findById(slotId).ifPresent(s -> s.status(SlotStatus.UNAVAILABLE));
            slots.flush();
            boolean left = slots.findByInterviewIdOrderByStartsAt(interviewId).stream()
                    .anyMatch(s -> s.status() == SlotStatus.OFFERED && s.startsAt().isAfter(clock.instant()));
            if (!left) {
                flagNow(interviews.findById(interviewId).orElseThrow(Booking::notFound), Attention.NO_SLOT_LEFT,
                        "Tous les créneaux proposés au candidat ont été pris : proposez-en de nouveaux.",
                        "كل المواعيد المقترحة على المترشح لم تعد متاحة: اقترح مواعيد جديدة.",
                        "Every proposed time has been taken: offer new ones.");
            }
        });
    }

    private void flag(UUID interviewId, Attention reason, String fr, String ar, String en) {
        transaction.executeWithoutResult(status -> interviews.findById(interviewId)
                .ifPresent(interview -> flagNow(interview, reason, fr, ar, en)));
    }

    private void flagNow(Interview interview, Attention reason, String fr, String ar, String en) {
        if (interview.attention() != reason) {
            interview.flag(reason);
            notifier.staffAttention(notifier.context(interview), interview.createdBy(), fr, ar, en);
        }
    }

    private static ApiException taken() {
        return ApiException.conflict("interview.slot_taken", "Ce créneau n'est plus disponible");
    }

    private static ApiException notFound() {
        return ApiException.notFound("interview.not_found", "Entretien introuvable");
    }
}

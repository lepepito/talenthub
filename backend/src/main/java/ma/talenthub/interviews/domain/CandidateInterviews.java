package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.CandidateLinks;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.InterviewMode;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.SlotStatus;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ce que le candidat voit et fait avec son lien personnel : choisir un créneau, signaler qu'aucun ne
 * convient ou qu'il ne pourra pas venir, ajouter l'entretien à son agenda.
 */
@Service
public class CandidateInterviews {

    public record Choice(UUID id, Instant start, Instant end) {
    }

    /**
     * @param location  lien ou adresse, seulement une fois confirmé
     * @param answered  le candidat a déjà signalé un empêchement, le recruteur doit répondre
     */
    public record Meeting(UUID id, InterviewStatus status, InterviewMode mode, int durationMinutes, String location,
            String note, Instant startsAt, Instant endsAt, List<Choice> slots, boolean answered) {
    }

    public record Meetings(String timeZone, List<Meeting> interviews) {
    }

    private record Pending(Interview interview, List<InterviewSlot> offered, List<UUID> mandatory) {
    }

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;
    private final InterviewSlotRepository slots;
    private final Availability availability;
    private final Booking booking;
    private final InterviewNotifier notifier;
    private final CandidateLinks links;
    private final Applications applications;
    private final CompanyDirectory companies;
    private final AuditTrail audit;
    private final Clock clock;
    private final TransactionTemplate transaction;

    CandidateInterviews(InterviewRepository interviews, InterviewParticipantRepository participants,
            InterviewSlotRepository slots, Availability availability, Booking booking, InterviewNotifier notifier,
            CandidateLinks links, Applications applications, CompanyDirectory companies, AuditTrail audit,
            Clock clock, PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.participants = participants;
        this.slots = slots;
        this.availability = availability;
        this.booking = booking;
        this.notifier = notifier;
        this.links = links;
        this.applications = applications;
        this.companies = companies;
        this.audit = audit;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public Meetings list(String token) {
        return as(token, link -> {
            record Loaded(String zone, List<Meeting> confirmed, List<Pending> pending) {
            }
            Loaded loaded = transaction.execute(status -> {
                ApplicationRef application = links.resolve(link);
                List<Meeting> confirmed = new ArrayList<>();
                List<Pending> pending = new ArrayList<>();
                Instant now = clock.instant();
                for (Interview interview : interviews.findByApplicationIdOrderByCreatedAtDesc(application.id())) {
                    if (interview.status() == InterviewStatus.CONFIRMED && interview.endsAt().isAfter(now)) {
                        confirmed.add(meeting(interview, List.of()));
                    } else if (interview.status() == InterviewStatus.PROPOSED
                            && application.status() == ApplicationStatus.ACTIVE) {
                        pending.add(new Pending(interview, slots.findByInterviewIdOrderByStartsAt(interview.getId())
                                .stream()
                                .filter(s -> s.status() == SlotStatus.OFFERED && s.startsAt().isAfter(now))
                                .toList(),
                                participants.findByInterviewId(interview.getId()).stream()
                                        .filter(InterviewParticipant::mandatory)
                                        .map(InterviewParticipant::userId)
                                        .toList()));
                    }
                }
                return new Loaded(companies.get(TenantContext.require()).timezone(), confirmed, pending);
            });
            List<Meeting> result = new ArrayList<>(loaded.confirmed());
            loaded.pending().forEach(p -> result.add(meeting(p.interview(), free(p))));
            return new Meetings(loaded.zone(), result);
        });
    }

    /** Seuls les créneaux encore libres pour tous les intervenants obligatoires sont montrés. */
    private List<Choice> free(Pending pending) {
        if (pending.offered().isEmpty()) {
            return List.of();
        }
        Map<UUID, Availability.Person> read = availability.read(pending.mandatory(),
                pending.offered().getFirst().startsAt(), pending.offered().getLast().endsAt(), pending.interview(),
                false);
        return pending.offered().stream()
                .filter(slot -> read.values().stream().allMatch(person -> person.reachable()
                        && person.busy().stream().noneMatch(b -> b.overlaps(slot.startsAt(), slot.endsAt()))))
                .map(slot -> new Choice(slot.getId(), slot.startsAt(), slot.endsAt()))
                .toList();
    }

    private static Meeting meeting(Interview interview, List<Choice> choices) {
        boolean confirmed = interview.status() == InterviewStatus.CONFIRMED;
        Attention attention = interview.attention();
        return new Meeting(interview.getId(), interview.status(), interview.mode(), interview.durationMinutes(),
                confirmed ? interview.location() : null, interview.note(), interview.startsAt(), interview.endsAt(),
                choices, attention == Attention.SLOTS_DECLINED || attention == Attention.CANDIDATE_UNAVAILABLE);
    }

    public void choose(String token, UUID interviewId, UUID slotId, String timeZone) {
        String zone = timeZone != null && ZoneId.getAvailableZoneIds().contains(timeZone) ? timeZone : null;
        as(token, link -> {
            transaction.executeWithoutResult(status -> own(link, interviewId));
            booking.confirm(interviewId, slotId, null, zone);
            return null;
        });
    }

    /** Aucun créneau ne convient, ou le candidat ne pourra pas venir : au recruteur de répondre. */
    public void decline(String token, UUID interviewId, String message) {
        String text = message == null || message.isBlank() ? null : message.strip();
        if (text != null && text.length() > 1000) {
            throw ApiException.badRequest("interview.too_long", "Texte trop long");
        }
        as(token, link -> {
            transaction.executeWithoutResult(status -> {
                Interview interview = own(link, interviewId);
                if (interview.status() == InterviewStatus.CANCELLED) {
                    throw ApiException.conflict("interview.cancelled", "Cet entretien est annulé");
                }
                boolean confirmed = interview.status() == InterviewStatus.CONFIRMED;
                interview.candidateSays(confirmed ? Attention.CANDIDATE_UNAVAILABLE : Attention.SLOTS_DECLINED, text);
                applications.recordActivity(interview.applicationId(), Activity.INTERVIEW_DECLINED, null,
                        Map.of("interviewId", interviewId.toString()));
                audit.record("interview.declined", "interview", interviewId);
                String said = text == null ? "" : " « " + text + " »";
                InterviewNotifier.Context context = notifier.context(interview);
                if (confirmed) {
                    notifier.staffAttention(context, interview.createdBy(),
                            "Le candidat ne pourra pas venir à l'horaire confirmé." + said,
                            "لن يتمكن المترشح من الحضور في الموعد المؤكد." + said,
                            "The candidate cannot make the confirmed time." + said);
                } else {
                    notifier.staffAttention(context, interview.createdBy(),
                            "Aucun des créneaux proposés ne convient au candidat." + said,
                            "لا يناسب المترشح أي من المواعيد المقترحة." + said,
                            "None of the proposed times suits the candidate." + said);
                }
            });
            return null;
        });
    }

    /** Invitation à ajouter à l'agenda du candidat. */
    public String invitation(String token, UUID interviewId) {
        return as(token, link -> transaction.execute(status -> {
            Interview interview = own(link, interviewId);
            if (interview.status() != InterviewStatus.CONFIRMED) {
                throw ApiException.notFound("interview.not_found", "Entretien introuvable");
            }
            return notifier.invitation(notifier.context(interview), false).ics();
        }));
    }

    private Interview own(CandidateLinks.Link link, UUID interviewId) {
        ApplicationRef application = links.resolve(link);
        return interviews.findById(interviewId)
                .filter(i -> i.applicationId().equals(application.id()))
                .orElseThrow(() -> ApiException.notFound("interview.not_found", "Entretien introuvable"));
    }

    private <T> T as(String token, java.util.function.Function<CandidateLinks.Link, T> work) {
        CandidateLinks.Link link = links.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
        return TenantContext.call(link.tenantId(), () -> work.apply(link));
    }
}

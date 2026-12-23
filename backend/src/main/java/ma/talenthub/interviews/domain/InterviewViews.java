package ma.talenthub.interviews.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.interviews.Attention;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.InterviewMode;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.interviews.SlotStatus;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import org.springframework.stereotype.Component;

/** Présentation des entretiens à l'équipe de recrutement. */
@Component
public class InterviewViews {

    public record Participant(UUID userId, String name, boolean mandatory, CalendarState calendarState,
            Instant observedStart, Instant observedEnd, List<Range> conflicts) {
    }

    public record Range(Instant start, Instant end) {
    }

    public record Slot(UUID id, Instant start, Instant end, SlotStatus status) {
    }

    public record Item(UUID id, UUID applicationId, UUID offerId, String offerTitle, String candidateName,
            InterviewMode mode, String location, int durationMinutes, String note, InterviewStatus status,
            Attention attention, String candidateMessage, Instant startsAt, Instant endsAt, Instant createdAt,
            UUID createdBy, List<Participant> participants, List<Slot> slots) {
    }

    private final InterviewParticipantRepository participants;
    private final InterviewSlotRepository slots;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;

    InterviewViews(InterviewParticipantRepository participants, InterviewSlotRepository slots,
            Applications applications, Candidates candidates, OfferCatalog offers, UserDirectory users) {
        this.participants = participants;
        this.slots = slots;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
    }

    List<Item> of(List<Interview> interviews) {
        if (interviews.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = interviews.stream().map(Interview::getId).toList();
        Map<UUID, List<InterviewParticipant>> teams = participants.findByInterviewIdIn(ids).stream()
                .collect(Collectors.groupingBy(InterviewParticipant::interviewId));
        Map<UUID, List<InterviewSlot>> proposals = slots.findByInterviewIdIn(ids).stream()
                .collect(Collectors.groupingBy(InterviewSlot::interviewId));
        Map<UUID, ApplicationRef> refs = interviews.stream().map(Interview::applicationId).distinct()
                .map(applications::find)
                .flatMap(java.util.Optional::stream)
                .collect(Collectors.toMap(ApplicationRef::id, a -> a));
        Map<UUID, CandidateView> people = candidates.byIds(refs.values().stream().map(ApplicationRef::candidateId)
                .toList());
        Map<UUID, OfferView> offerViews = offers.byIds(refs.values().stream().map(ApplicationRef::offerId)
                .distinct().toList());
        Collection<UUID> userIds = Stream.concat(
                teams.values().stream().flatMap(List::stream).map(InterviewParticipant::userId),
                interviews.stream().map(Interview::createdBy))
                .filter(Objects::nonNull).distinct().toList();
        Map<UUID, UserView> names = users.byIds(userIds);
        return interviews.stream().map(interview -> {
            ApplicationRef ref = refs.get(interview.applicationId());
            CandidateView candidate = people.get(ref.candidateId());
            return new Item(interview.getId(), ref.id(), ref.offerId(), offerViews.get(ref.offerId()).title(),
                    (candidate.firstName() + " " + candidate.lastName()).strip(), interview.mode(),
                    interview.location(), interview.durationMinutes(), interview.note(), interview.status(),
                    interview.attention(), interview.candidateMessage(), interview.startsAt(), interview.endsAt(),
                    interview.getCreatedAt(), interview.createdBy(),
                    teams.getOrDefault(interview.getId(), List.of()).stream()
                            .map(p -> participant(p, names))
                            .toList(),
                    proposals.getOrDefault(interview.getId(), List.of()).stream()
                            .sorted(java.util.Comparator.comparing(InterviewSlot::startsAt))
                            .map(s -> new Slot(s.getId(), s.startsAt(), s.endsAt(), s.status()))
                            .toList());
        }).toList();
    }

    private static Participant participant(InterviewParticipant participant, Map<UUID, UserView> names) {
        UserView user = names.get(participant.userId());
        return new Participant(participant.userId(), user == null ? "" : user.fullName(), participant.mandatory(),
                participant.calendarState(), participant.observedStart(), participant.observedEnd(),
                participant.conflicts().stream().map(c -> new Range(c.start(), c.end())).toList());
    }
}

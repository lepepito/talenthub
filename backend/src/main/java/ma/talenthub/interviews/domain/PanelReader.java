package ma.talenthub.interviews.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.interviews.InterviewPanels;
import ma.talenthub.interviews.InterviewStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class PanelReader implements InterviewPanels {

    private final InterviewRepository interviews;
    private final InterviewParticipantRepository participants;

    PanelReader(InterviewRepository interviews, InterviewParticipantRepository participants) {
        this.interviews = interviews;
        this.participants = participants;
    }

    @Override
    public List<Seat> ofApplication(UUID applicationId) {
        List<Interview> held = interviews.findByApplicationIdAndStatusNot(applicationId, InterviewStatus.CANCELLED);
        return seats(held, participants.findByInterviewIdIn(held.stream().map(Interview::getId).toList()));
    }

    @Override
    public List<Seat> ofUser(UUID userId) {
        List<InterviewParticipant> mine = participants.findByUserId(userId);
        List<Interview> held = interviews.findByIdIn(mine.stream().map(InterviewParticipant::interviewId).toList())
                .stream()
                .filter(i -> i.status() != InterviewStatus.CANCELLED)
                .toList();
        return seats(held, mine);
    }

    private static List<Seat> seats(List<Interview> held, List<InterviewParticipant> participations) {
        Map<UUID, Interview> byId = held.stream().collect(Collectors.toMap(Interview::getId, Function.identity()));
        return participations.stream()
                .filter(p -> byId.containsKey(p.interviewId()))
                .map(p -> {
                    Interview i = byId.get(p.interviewId());
                    return new Seat(i.applicationId(), i.stageId(), p.userId(), i.status(), i.startsAt());
                })
                .toList();
    }
}

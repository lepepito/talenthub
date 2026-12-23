package ma.talenthub.interviews.domain;

import java.time.Clock;
import ma.talenthub.applications.ApplicationClosed;
import ma.talenthub.applications.ApplicationsMerged;
import ma.talenthub.interviews.InterviewStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Les entretiens suivent le sort de leur candidature, dans la même transaction. */
@Component
class InterviewApplicationListener {

    private final InterviewRepository interviews;
    private final InterviewService service;
    private final Clock clock;

    InterviewApplicationListener(InterviewRepository interviews, InterviewService service, Clock clock) {
        this.interviews = interviews;
        this.service = service;
        this.clock = clock;
    }

    /**
     * Refus ou retrait : les entretiens à venir sont annulés. Le candidat n'est prévenu que s'il avait un
     * rendez-vous confirmé, à retirer de son agenda.
     */
    @EventListener
    void on(ApplicationClosed event) {
        interviews.findByApplicationIdAndStatusNot(event.applicationId(), InterviewStatus.CANCELLED).stream()
                .filter(i -> i.status() == InterviewStatus.PROPOSED || i.endsAt().isAfter(clock.instant()))
                .forEach(interview -> service.cancel(interview, interview.status() == InterviewStatus.CONFIRMED,
                        null));
    }

    @EventListener
    void on(ApplicationsMerged event) {
        interviews.findByApplicationIdOrderByCreatedAtDesc(event.mergedApplicationId())
                .forEach(interview -> interview.moveTo(event.keptApplicationId()));
    }
}

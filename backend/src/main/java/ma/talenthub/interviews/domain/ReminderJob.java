package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.shared.jobs.JobHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

/** Rappel envoyé la veille de l'entretien, s'il a toujours lieu à la même heure. */
@Component
class ReminderJob implements JobHandler {

    static final String TYPE = "interview.reminder";

    private final InterviewRepository interviews;
    private final InterviewNotifier notifier;
    private final Clock clock;
    private final TransactionTemplate transaction;

    ReminderJob(InterviewRepository interviews, InterviewNotifier notifier, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.interviews = interviews;
        this.notifier = notifier;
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
        Instant startsAt = Instant.parse(payload.path("startsAt").asString());
        transaction.executeWithoutResult(status -> interviews.findById(id)
                .filter(i -> i.status() == InterviewStatus.CONFIRMED && startsAt.equals(i.startsAt())
                        && i.remindedAt() == null && i.startsAt().isAfter(clock.instant()))
                .ifPresent(interview -> {
                    notifier.reminder(notifier.context(interview));
                    interview.reminded(clock.instant());
                }));
    }
}

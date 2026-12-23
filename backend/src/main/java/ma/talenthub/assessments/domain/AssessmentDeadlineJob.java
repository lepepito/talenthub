package ma.talenthub.assessments.domain;

import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** À l'échéance d'un test : remise de la copie dont le temps est écoulé, ou invitation périmée. */
@Component
class AssessmentDeadlineJob implements JobHandler {

    static final String TYPE = "assessment.deadline";

    private final TakingService taking;

    AssessmentDeadlineJob(TakingService taking) {
        this.taking = taking;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        taking.deadline(UUID.fromString(payload.path("sessionId").asString()));
    }
}

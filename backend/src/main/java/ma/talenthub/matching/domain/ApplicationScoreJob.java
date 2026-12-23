package ma.talenthub.matching.domain;

import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Calcule le score d'une candidature dont le CV vient d'être lu. */
@Component
class ApplicationScoreJob implements JobHandler {

    static final String TYPE = "application.score";

    private final MatchingService matching;

    ApplicationScoreJob(MatchingService matching) {
        this.matching = matching;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        matching.compute(UUID.fromString(payload.path("applicationId").asString()));
    }
}

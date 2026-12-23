package ma.talenthub.search.domain;

import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import ma.talenthub.shared.jobs.JobQueue;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Reconstruit l'index d'une entreprise par lots ; chaque lot programme le suivant. */
@Component
class ReindexJob implements JobHandler {

    static final String TYPE = "search.reindex";
    private static final int BATCH = 200;

    private final CandidateIndexer indexer;
    private final JobQueue jobs;

    ReindexJob(CandidateIndexer indexer, JobQueue jobs) {
        this.indexer = indexer;
        this.jobs = jobs;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        String after = payload.path("after").asString(null);
        UUID next = indexer.refreshBatch(after == null ? null : UUID.fromString(after), BATCH);
        if (next != null) {
            jobs.enqueue(TYPE, Map.of("after", next.toString()));
        }
    }

    @Override
    public int maxAttempts() {
        return 10;
    }
}

package ma.talenthub.search.domain;

import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import ma.talenthub.shared.jobs.JobQueue;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Met à jour la fiche d'un candidat dans l'index. */
@Component
class IndexCandidateJob implements JobHandler {

    static final String TYPE = "search.index";

    private final CandidateIndexer indexer;

    IndexCandidateJob(CandidateIndexer indexer) {
        this.indexer = indexer;
    }

    static void enqueue(JobQueue jobs, UUID candidateId) {
        jobs.enqueue(TYPE, Map.of("candidateId", candidateId.toString()));
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        indexer.refresh(UUID.fromString(payload.required("candidateId").asString()));
    }

    /** Une indisponibilité du moteur peut durer : plus d'essais que les autres tâches. */
    @Override
    public int maxAttempts() {
        return 10;
    }
}

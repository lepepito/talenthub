package ma.talenthub.shared.storage;

import ma.talenthub.shared.jobs.JobHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Supprime des fichiers après la validation de la transaction qui a retiré leurs références. */
@Component
public class StorageDeletionJob implements JobHandler {

    public static final String TYPE = "storage.delete";

    private final FileStorage storage;

    StorageDeletionJob(FileStorage storage) {
        this.storage = storage;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        payload.path("keys").forEach(key -> storage.delete(key.asString()));
    }

    /** Un fichier personnel qui doit disparaître : on insiste bien plus que pour un e-mail. */
    @Override
    public int maxAttempts() {
        return 20;
    }
}

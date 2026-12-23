package ma.talenthub.shared.jobs;

import tools.jackson.databind.JsonNode;

/**
 * Traitement d'un type de tâche de fond, exécuté par le worker au nom de l'entreprise de la tâche.
 * Une tâche peut être rejouée après une panne : le traitement doit pouvoir être relancé sans dégât.
 */
public interface JobHandler {

    String type();

    void handle(JsonNode payload) throws Exception;

    default int maxAttempts() {
        return 5;
    }

    /** Appelé quand la dernière tentative a échoué. */
    default void onFinalFailure(JsonNode payload, Exception error) {
    }
}

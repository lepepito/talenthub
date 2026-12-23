package ma.talenthub.applications;

import java.util.UUID;

/** Un test a quitté la bibliothèque : les étapes qui l'envoyaient ne doivent plus le désigner. */
public record TestRemoved(UUID assessmentId) {
}

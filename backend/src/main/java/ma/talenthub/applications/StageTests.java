package ma.talenthub.applications;

import java.util.UUID;

/** Tests en ligne qu'une étape du pipeline peut envoyer ; fourni par le module des tests. */
public interface StageTests {

    /** Vrai si le test existe dans l'entreprise courante et n'est pas archivé. */
    boolean available(UUID assessmentId);

    /** Vrai si le test a un seuil de réussite, sans lequel rien ne fait avancer le candidat. */
    boolean hasPassScore(UUID assessmentId);
}

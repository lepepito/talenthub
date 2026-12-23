package ma.talenthub.compliance;

import java.util.UUID;

/**
 * Réponses facultatives au questionnaire d'équité (C6). Elles ne sont lisibles qu'agrégées : aucune
 * API ne les rend pour une candidature donnée.
 */
public interface SelfDeclarations {

    /** Réponses du formulaire ; {@code null} signifie « je préfère ne pas répondre ». */
    record Declaration(Gender gender, AgeRange ageRange) {

        public boolean empty() {
            return gender == null && ageRange == null;
        }
    }

    /** Sans effet si la candidature a déjà une réponse ou si la réponse est vide. */
    void record(UUID applicationId, Declaration declaration);
}

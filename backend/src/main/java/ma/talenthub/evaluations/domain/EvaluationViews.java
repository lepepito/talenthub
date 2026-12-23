package ma.talenthub.evaluations.domain;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.evaluations.Recommendation;

/** Ce que l'interface lit des évaluations. Les champs masqués sont {@code null}, jamais envoyés. */
public final class EvaluationViews {

    private EvaluationViews() {
    }

    /** Une évaluation ; {@code score} est la moyenne pondérée sur 4. */
    public record Sheet(UUID evaluatorId, String evaluatorName, List<Rating> ratings, String comment,
            Recommendation recommendation, Double score, Instant submittedAt, Instant updatedAt) {
    }

    /** Une personne attendue : demandée, ou intervenante d'un entretien de l'étape. */
    public record Evaluator(UUID userId, String name, boolean submitted, boolean requested, boolean interviewer) {
    }

    public record Summary(int count, Double average, Map<Recommendation, Long> recommendations) {
    }

    /**
     * L'évaluation d'une candidature à une étape.
     *
     * @param mine       la mienne, brouillon ou envoyée
     * @param others     celles des autres, envoyées ; {@code null} tant que je n'ai pas le droit de les voir
     * @param canReveal  je ne suis pas attendu : je peux voir les avis en renonçant à donner le mien
     * @param revealed   je les ai consultés ainsi
     */
    public record StageEvaluations(UUID stageId, String stageName, boolean current, List<Criterion> criteria,
            boolean configured, Sheet mine, List<Evaluator> evaluators, List<Sheet> others, Summary summary,
            boolean canEvaluate, boolean canReveal, boolean revealed) {
    }

    /** Le nom et le poste sont donnés ici : un évaluateur sollicité n'a pas forcément accès à la fiche. */
    public record ApplicationEvaluations(String firstName, String lastName, String offerTitle,
            List<StageEvaluations> stages) {
    }

    /** Une évaluation que j'ai à rendre. {@code canOpen} : je peux aussi consulter la candidature. */
    public record Pending(UUID applicationId, UUID stageId, String stageName, String firstName, String lastName,
            UUID offerId, String offerTitle, Instant interviewAt, String requestedBy, boolean draft,
            boolean canOpen) {
    }
}

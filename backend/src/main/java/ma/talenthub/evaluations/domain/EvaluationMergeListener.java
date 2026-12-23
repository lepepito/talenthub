package ma.talenthub.evaluations.domain;

import ma.talenthub.applications.ApplicationsMerged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Fusion de doublons : les évaluations et les demandes suivent la candidature gardée. Quand une même
 * personne a évalué les deux à la même étape, la seconde reste sur la candidature fermée.
 */
@Component
class EvaluationMergeListener {

    private final EvaluationRepository evaluations;
    private final EvaluationAccessRepository access;

    EvaluationMergeListener(EvaluationRepository evaluations, EvaluationAccessRepository access) {
        this.evaluations = evaluations;
        this.access = access;
    }

    @EventListener
    void on(ApplicationsMerged event) {
        for (Evaluation evaluation : evaluations.findByApplicationId(event.mergedApplicationId())) {
            if (evaluations.findByApplicationIdAndStageIdAndEvaluatorId(event.keptApplicationId(),
                    evaluation.stageId(), evaluation.evaluatorId()).isEmpty()) {
                evaluation.moveTo(event.keptApplicationId());
            }
        }
        for (EvaluationAccess theirs : access.findByApplicationId(event.mergedApplicationId())) {
            if (access.findByApplicationIdAndStageIdAndUserId(event.keptApplicationId(), theirs.stageId(),
                    theirs.userId()).isEmpty()) {
                theirs.moveTo(event.keptApplicationId());
            }
        }
    }
}

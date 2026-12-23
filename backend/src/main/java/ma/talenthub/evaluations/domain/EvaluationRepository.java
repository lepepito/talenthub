package ma.talenthub.evaluations.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface EvaluationRepository extends JpaRepository<Evaluation, UUID> {

    List<Evaluation> findByApplicationId(UUID applicationId);

    List<Evaluation> findByApplicationIdIn(Collection<UUID> applicationIds);

    Optional<Evaluation> findByApplicationIdAndStageIdAndEvaluatorId(UUID applicationId, UUID stageId,
            UUID evaluatorId);

    List<Evaluation> findByEvaluatorId(UUID evaluatorId);
}

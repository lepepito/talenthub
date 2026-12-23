package ma.talenthub.evaluations.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface EvaluationAccessRepository extends JpaRepository<EvaluationAccess, UUID> {

    List<EvaluationAccess> findByApplicationId(UUID applicationId);

    Optional<EvaluationAccess> findByApplicationIdAndStageIdAndUserId(UUID applicationId, UUID stageId, UUID userId);

    List<EvaluationAccess> findByUserId(UUID userId);
}

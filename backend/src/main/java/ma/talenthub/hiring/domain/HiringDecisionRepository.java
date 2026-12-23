package ma.talenthub.hiring.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.hiring.DecisionStatus;
import org.springframework.data.jpa.repository.JpaRepository;

interface HiringDecisionRepository extends JpaRepository<HiringDecision, UUID> {

    Optional<HiringDecision> findFirstByApplicationIdAndStatusNotOrderByCreatedAtDesc(UUID applicationId,
            DecisionStatus excluded);

    boolean existsByApplicationIdAndStatus(UUID applicationId, DecisionStatus status);

    List<HiringDecision> findByApplicationIdInOrderByCreatedAt(Collection<UUID> applicationIds);
}

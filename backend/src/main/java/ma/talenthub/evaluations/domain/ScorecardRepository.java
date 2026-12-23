package ma.talenthub.evaluations.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ScorecardRepository extends JpaRepository<Scorecard, UUID> {

    Optional<Scorecard> findByStageId(UUID stageId);

    List<Scorecard> findByStageIdIn(Collection<UUID> stageIds);
}

package ma.talenthub.matching.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface MatchScoreRepository extends JpaRepository<MatchScore, UUID> {

    Optional<MatchScore> findByApplicationId(UUID applicationId);

    List<MatchScore> findByApplicationIdIn(Collection<UUID> applicationIds);
}

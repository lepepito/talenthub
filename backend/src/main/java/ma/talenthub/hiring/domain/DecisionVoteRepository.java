package ma.talenthub.hiring.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DecisionVoteRepository extends JpaRepository<DecisionVote, UUID> {

    List<DecisionVote> findByDecisionIdOrderByCreatedAt(UUID decisionId);

    List<DecisionVote> findByDecisionIdIn(Collection<UUID> decisionIds);

    Optional<DecisionVote> findByDecisionIdAndUserId(UUID decisionId, UUID userId);

    List<DecisionVote> findByUserIdAndChoiceIsNull(UUID userId);
}

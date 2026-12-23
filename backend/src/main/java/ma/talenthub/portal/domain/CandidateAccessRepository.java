package ma.talenthub.portal.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CandidateAccessRepository extends JpaRepository<CandidateAccess, UUID> {

    Optional<CandidateAccess> findByTokenHashAndKind(String tokenHash, CandidateAccess.Kind kind);

    List<CandidateAccess> findByCandidateIdIn(Collection<UUID> candidateIds);

    List<CandidateAccess> findByCandidateIdAndExpiresAtBefore(UUID candidateId, Instant instant);
}

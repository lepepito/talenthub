package ma.talenthub.candidates.domain;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DuplicateDismissalRepository extends JpaRepository<DuplicateDismissal, UUID> {

    boolean existsByFirstCandidateIdAndSecondCandidateId(UUID first, UUID second);
}

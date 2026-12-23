package ma.talenthub.candidates.domain;

import java.util.Collection;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface DuplicateDismissalRepository extends JpaRepository<DuplicateDismissal, UUID> {

    boolean existsByFirstCandidateIdAndSecondCandidateId(UUID first, UUID second);

    void deleteByFirstCandidateIdInOrSecondCandidateIdIn(Collection<UUID> first, Collection<UUID> second);
}

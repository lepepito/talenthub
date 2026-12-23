package ma.talenthub.applications.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CandidateMergeRepository extends JpaRepository<CandidateMerge, UUID> {

    List<CandidateMerge> findByKeptIdAndUndoneAtIsNullOrderByCreatedAtDesc(UUID keptId);

    List<CandidateMerge> findByKeptIdInOrAbsorbedIdIn(Collection<UUID> keptIds, Collection<UUID> absorbedIds);
}

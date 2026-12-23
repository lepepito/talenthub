package ma.talenthub.talent.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface TalentPoolMemberRepository extends JpaRepository<TalentPoolMember, UUID> {

    List<TalentPoolMember> findByCandidateIdIn(Collection<UUID> candidateIds);

    Page<TalentPoolMember> findByPoolIdOrderByCreatedAtDesc(UUID poolId, Pageable page);

    List<TalentPoolMember> findByPoolId(UUID poolId);

    @Query("select m.poolId as poolId, count(m) as members from TalentPoolMember m group by m.poolId")
    List<PoolSize> sizes();

    interface PoolSize {

        UUID getPoolId();

        long getMembers();
    }
}

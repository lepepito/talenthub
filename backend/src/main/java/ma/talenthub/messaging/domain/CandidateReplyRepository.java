package ma.talenthub.messaging.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CandidateReplyRepository extends JpaRepository<CandidateReply, UUID> {

    List<CandidateReply> findByApplicationIdIn(Collection<UUID> applicationIds);

    List<CandidateReply> findByCandidateId(UUID candidateId);

    List<CandidateReply> findByCandidateIdInOrApplicationIdInOrderByCreatedAt(Collection<UUID> candidateIds,
            Collection<UUID> applicationIds);

    @Query("select distinct r.applicationId from CandidateReply r where r.applicationId in :ids and r.readAt is null")
    List<UUID> unread(Collection<UUID> ids);
}

package ma.talenthub.messaging.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CandidateReplyRepository extends JpaRepository<CandidateReply, UUID> {

    List<CandidateReply> findByApplicationIdIn(Collection<UUID> applicationIds);

    List<CandidateReply> findByCandidateId(UUID candidateId);

    List<CandidateReply> findByCandidateIdInOrApplicationIdInOrderByCreatedAt(Collection<UUID> candidateIds,
            Collection<UUID> applicationIds);

    @Query("select distinct r.applicationId from CandidateReply r where r.applicationId in :ids and r.readAt is null")
    List<UUID> unread(Collection<UUID> ids);

    /*
     * Mise à jour groupée, sans verrou de version : deux lectures en même temps (deux recruteurs, ou
     * une page qui la demande deux fois) ne se gênent pas, et la première date de lecture est gardée.
     */
    @Modifying
    @Query("update CandidateReply r set r.readAt = :at, r.readBy = :userId "
            + "where r.applicationId in :ids and r.readAt is null")
    void markRead(Collection<UUID> ids, UUID userId, Instant at);
}

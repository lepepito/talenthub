package ma.talenthub.messaging.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByApplicationIdIn(Collection<UUID> applicationIds);

    List<Message> findByCandidateId(UUID candidateId);

    List<Message> findByCandidateIdInOrApplicationIdInOrderByCreatedAt(Collection<UUID> candidateIds,
            Collection<UUID> applicationIds);

    /** Sans contrôle de version : l'effacement l'emporte sur un envoi qui note son résultat au même moment. */
    @Modifying
    @Transactional
    @Query("delete from Message m where m.id in :ids")
    void eraseByIds(@Param("ids") Collection<UUID> ids);
}

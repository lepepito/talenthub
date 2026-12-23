package ma.talenthub.messaging.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface MessageRepository extends JpaRepository<Message, UUID> {

    List<Message> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<Message> findByCandidateId(UUID candidateId);

    List<Message> findByCandidateIdInOrApplicationIdInOrderByCreatedAt(Collection<UUID> candidateIds,
            Collection<UUID> applicationIds);
}

package ma.talenthub.collaboration.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoteMentionRepository extends JpaRepository<NoteMention, UUID> {

    List<NoteMention> findByNoteIdIn(Collection<UUID> noteIds);

    List<NoteMention> findTop30ByUserIdOrderByCreatedAtDesc(UUID userId);
}

package ma.talenthub.collaboration.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoteRepository extends JpaRepository<Note, UUID> {

    List<Note> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<Note> findByApplicationIdInOrderByCreatedAt(Collection<UUID> applicationIds);
}

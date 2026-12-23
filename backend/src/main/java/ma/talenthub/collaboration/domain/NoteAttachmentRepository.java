package ma.talenthub.collaboration.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface NoteAttachmentRepository extends JpaRepository<NoteAttachment, UUID> {

    List<NoteAttachment> findByNoteIdInOrderByCreatedAt(Collection<UUID> noteIds);
}

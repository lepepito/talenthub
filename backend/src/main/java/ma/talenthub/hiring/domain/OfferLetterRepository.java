package ma.talenthub.hiring.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import ma.talenthub.hiring.LetterStatus;
import org.springframework.data.jpa.repository.JpaRepository;

interface OfferLetterRepository extends JpaRepository<OfferLetter, UUID> {

    List<OfferLetter> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    boolean existsByApplicationIdAndStatusIn(UUID applicationId, Collection<LetterStatus> statuses);

    List<OfferLetter> findByApplicationIdInOrderByCreatedAt(Collection<UUID> applicationIds);
}

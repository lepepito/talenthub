package ma.talenthub.applications.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface StageRepository extends JpaRepository<Stage, UUID> {

    List<Stage> findByOfferIdOrderByPosition(UUID offerId);

    List<Stage> findByOfferIdIsNullOrderByPosition();

    List<Stage> findByAssessmentId(UUID assessmentId);
}

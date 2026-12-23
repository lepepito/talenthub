package ma.talenthub.assessments.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface AssessmentRepository extends JpaRepository<Assessment, UUID> {

    List<Assessment> findByArchivedAtIsNullOrderByTitle();
}

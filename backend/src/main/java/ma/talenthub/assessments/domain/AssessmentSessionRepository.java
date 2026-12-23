package ma.talenthub.assessments.domain;

import java.util.Collection;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.assessments.AssessmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface AssessmentSessionRepository extends JpaRepository<AssessmentSession, UUID> {

    /** Met à la file les écritures d'une même copie : sauvegarde automatique, remise, échéance. */
    @Transactional
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AssessmentSession s where s.id = :id")
    Optional<AssessmentSession> lockById(@Param("id") UUID id);

    List<AssessmentSession> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<AssessmentSession> findByApplicationIdInOrderByCreatedAt(Collection<UUID> applicationIds);

    List<AssessmentSession> findByStatusOrderBySubmittedAt(AssessmentStatus status);

    boolean existsByAssessmentId(UUID assessmentId);

    boolean existsByApplicationIdAndAssessmentIdAndStatusIn(UUID applicationId, UUID assessmentId,
            Collection<AssessmentStatus> statuses);
}

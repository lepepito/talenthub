package ma.talenthub.applications.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.applications.ApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {

    List<JobApplication> findByOfferIdOrderByAppliedAtDesc(UUID offerId);

    List<JobApplication> findByCandidateIdOrderByAppliedAtDesc(UUID candidateId);

    Optional<JobApplication> findFirstByOfferIdAndCandidateIdAndStatusIn(UUID offerId, UUID candidateId,
            Collection<ApplicationStatus> statuses);

    List<JobApplication> findByCvDocumentId(UUID documentId);

    boolean existsByStageId(UUID stageId);

    boolean existsByOfferId(UUID offerId);

    record OfferCount(UUID offerId, ApplicationStatus status, long total) {
    }

    @Query("""
            select new ma.talenthub.applications.domain.JobApplicationRepository$OfferCount(a.offerId, a.status, count(a))
            from JobApplication a
            where a.offerId in :offerIds
            group by a.offerId, a.status
            """)
    List<OfferCount> countByOffer(Collection<UUID> offerIds);
}

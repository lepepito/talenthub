package ma.talenthub.applications.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    List<JobApplication> findByMergedIntoIn(Collection<UUID> ids);

    long countByAppliedAtGreaterThanEqualAndStatusNot(Instant since, ApplicationStatus status);

    /**
     * Ces candidatures et celles que des fusions leur ont rattachées, avec pour chacune la candidature
     * demandée qui la reprend : les échanges des unes et des autres se lisent ensemble.
     */
    default Map<UUID, UUID> lineage(Collection<UUID> ids) {
        Map<UUID, UUID> keptBy = new LinkedHashMap<>();
        ids.forEach(id -> keptBy.put(id, id));
        Collection<UUID> frontier = ids;
        while (!frontier.isEmpty()) {
            List<UUID> next = new ArrayList<>();
            for (JobApplication merged : findByMergedIntoIn(frontier)) {
                if (keptBy.putIfAbsent(merged.getId(), keptBy.get(merged.getMergedInto())) == null) {
                    next.add(merged.getId());
                }
            }
            frontier = next;
        }
        return keptBy;
    }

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

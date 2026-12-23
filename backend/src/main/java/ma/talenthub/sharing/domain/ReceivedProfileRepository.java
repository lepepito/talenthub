package ma.talenthub.sharing.domain;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ReceivedProfileRepository extends JpaRepository<ReceivedProfile, UUID> {

    boolean existsByShareId(UUID shareId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReceivedProfile r where r.shareId = :shareId")
    Optional<ReceivedProfile> lockByShareId(UUID shareId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReceivedProfile r where r.id = :id")
    Optional<ReceivedProfile> lockById(UUID id);

    List<ReceivedProfile> findByStatusInOrderByCreatedAtDesc(Collection<ReceivedProfile.Status> statuses);

    List<ReceivedProfile> findByStatusAndCreatedAtBefore(ReceivedProfile.Status status, Instant before);

    List<ReceivedProfile> findByCandidateId(UUID candidateId);

    long countByStatus(ReceivedProfile.Status status);

    /** Ce qui concerne une personne : ses fiches, ses candidatures ou ses adresses. */
    @Query("""
            select r from ReceivedProfile r
            where r.candidateId in :candidates or r.applicationId in :applications or lower(r.email) in :emails
            """)
    List<ReceivedProfile> about(Collection<UUID> candidates, Collection<UUID> applications, Collection<String> emails);
}

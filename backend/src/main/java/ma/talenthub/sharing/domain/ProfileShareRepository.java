package ma.talenthub.sharing.domain;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ProfileShareRepository extends JpaRepository<ProfileShare, UUID> {

    List<ProfileShare> findByCandidateIdOrderByCreatedAtDesc(UUID candidateId);

    List<ProfileShare> findByCandidateIdInOrderByCreatedAtDesc(Collection<UUID> candidateIds);

    List<ProfileShare> findByPartnershipIdAndStatus(UUID partnershipId, ProfileShare.Status status);

    /** Pour changer son état : la transmission et le retrait ne se croisent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ProfileShare s where s.id = :id")
    Optional<ProfileShare> lockById(UUID id);
}

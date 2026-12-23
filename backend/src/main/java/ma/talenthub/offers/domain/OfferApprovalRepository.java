package ma.talenthub.offers.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.offers.ApprovalStatus;
import org.springframework.data.jpa.repository.JpaRepository;

interface OfferApprovalRepository extends JpaRepository<OfferApproval, UUID> {

    Optional<OfferApproval> findFirstByOfferIdOrderByCreatedAtDescIdDesc(UUID offerId);

    List<OfferApproval> findByStatusAndCurrentApproverIdOrderByCreatedAt(ApprovalStatus status, UUID approverId);
}

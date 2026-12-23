package ma.talenthub.offers.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ApprovalRuleRepository extends JpaRepository<ApprovalRule, UUID> {

    List<ApprovalRule> findAllByOrderByPosition();
}

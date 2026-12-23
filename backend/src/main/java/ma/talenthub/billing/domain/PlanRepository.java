package ma.talenthub.billing.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface PlanRepository extends JpaRepository<Plan, String> {

    List<Plan> findAllByOrderByPositionAsc();
}

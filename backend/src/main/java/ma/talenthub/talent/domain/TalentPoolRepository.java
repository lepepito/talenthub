package ma.talenthub.talent.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface TalentPoolRepository extends JpaRepository<TalentPool, UUID> {

    List<TalentPool> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
}

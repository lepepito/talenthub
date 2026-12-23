package ma.talenthub.identity.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AgencyClientRepository extends JpaRepository<AgencyClient, UUID> {

    List<AgencyClient> findAllByOrderByNameAsc();

    boolean existsByNameIgnoreCase(String name);
}

package ma.talenthub.compliance.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SelfDeclarationRepository extends JpaRepository<SelfDeclaration, UUID> {

    boolean existsByApplicationId(UUID applicationId);

    List<SelfDeclaration> findByApplicationIdIn(Collection<UUID> applicationIds);
}

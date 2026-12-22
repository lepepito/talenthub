package ma.talenthub.identity.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.Query;

@Transactional(readOnly = true)
public interface CompanyRepository extends JpaRepository<Company, UUID> {

    Optional<Company> findBySlug(String slug);

    Optional<Company> findByCareerDomain(String careerDomain);

    Optional<Company> findFirstByType(CompanyType type);

    boolean existsBySlug(String slug);

    boolean existsByCareerDomainAndIdNot(String careerDomain, UUID id);

    List<Company> findByTypeNotOrderByName(CompanyType type);

    @Query("select c.id from Company c where c.type <> ma.talenthub.identity.CompanyType.PLATFORM")
    List<UUID> findClientIds();
}

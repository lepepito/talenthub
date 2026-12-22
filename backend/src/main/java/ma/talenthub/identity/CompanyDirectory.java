package ma.talenthub.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Lecture des entreprises pour les autres modules. */
public interface CompanyDirectory {

    CompanyView get(UUID id);

    Optional<CompanyView> findBySlug(String slug);

    Optional<CompanyView> findByCareerDomain(String domain);

    /** Toutes les entreprises clientes, pour les traitements planifiés du worker. */
    List<UUID> allCompanyIds();
}

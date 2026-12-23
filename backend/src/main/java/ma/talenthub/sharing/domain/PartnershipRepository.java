package ma.talenthub.sharing.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** La base ne rend que les liens de l'entreprise courante, qu'elle soit le cabinet ou le client. */
interface PartnershipRepository extends JpaRepository<Partnership, UUID> {

    List<Partnership> findAllByOrderByCreatedAtDesc();

    boolean existsByAgencyIdAndClientIdAndStatusIn(UUID agencyId, UUID clientId, Collection<Partnership.Status> in);

    boolean existsByAgencyIdAndContactIdAndStatusIn(UUID agencyId, UUID contactId,
            Collection<Partnership.Status> in);

    boolean existsByContactId(UUID contactId);

    long countByClientIdAndStatus(UUID clientId, Partnership.Status status);

    boolean existsByClientIdAndStatus(UUID clientId, Partnership.Status status);
}

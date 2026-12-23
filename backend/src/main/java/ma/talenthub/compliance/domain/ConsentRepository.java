package ma.talenthub.compliance.domain;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import ma.talenthub.compliance.ConsentPurpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface ConsentRepository extends JpaRepository<Consent, UUID> {

    List<Consent> findByCandidateIdOrderByGrantedAtDesc(UUID candidateId);

    List<Consent> findByCandidateIdInAndPurposeAndWithdrawnAtIsNull(Collection<UUID> candidateIds,
            ConsentPurpose purpose);
}

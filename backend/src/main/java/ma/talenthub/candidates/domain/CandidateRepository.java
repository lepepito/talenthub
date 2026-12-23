package ma.talenthub.candidates.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface CandidateRepository extends JpaRepository<Candidate, UUID> {

    Optional<Candidate> findByEmailNormalized(String emailNormalized);

    @Query("""
            select c.id from Candidate c
            where lower(concat(c.firstName, ' ', c.lastName)) like :pattern
               or lower(concat(c.lastName, ' ', c.firstName)) like :pattern
               or c.emailNormalized like :pattern
               or c.phoneNormalized like :phonePattern
            """)
    List<UUID> matching(String pattern, String phonePattern);
}

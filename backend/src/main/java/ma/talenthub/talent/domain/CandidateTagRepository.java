package ma.talenthub.talent.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface CandidateTagRepository extends JpaRepository<CandidateTag, UUID> {

    List<CandidateTag> findByCandidateIdIn(Collection<UUID> candidateIds);

    Optional<CandidateTag> findFirstByLabelIgnoreCaseOrderByCreatedAtAsc(String label);

    /** Étiquettes utilisées, sans distinction de casse, avec le nombre de candidats. */
    @Query("""
            select min(t.label) as label, count(t) as candidates
              from CandidateTag t
             group by lower(t.label)
             order by count(t) desc, min(t.label)
            """)
    List<TagCount> counts();

    interface TagCount {

        String getLabel();

        long getCandidates();
    }
}

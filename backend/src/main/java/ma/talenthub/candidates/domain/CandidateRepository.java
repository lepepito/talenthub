package ma.talenthub.candidates.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface CandidateRepository extends JpaRepository<Candidate, UUID> {

    Optional<Candidate> findByEmailNormalized(String emailNormalized);

    @Query("""
            select c.id from Candidate c
            where c.anonymizedAt is null and c.mergedInto is null and c.lastActivityAt < :cutoff
            order by c.lastActivityAt""")
    List<UUID> findInactive(Instant cutoff);

    long countByAnonymizedAtIsNotNullAndMergedIntoIsNull();

    @Query("""
            select c.id from Candidate c
            where c.anonymizedAt is null and c.mergedInto is null and c.id > :after
            order by c.id""")
    List<UUID> findSearchableAfter(UUID after, Limit limit);

    List<Candidate> findByMergedInto(UUID mergedInto);

    /** Une adresse ou un nom d'un profil absorbé mène au profil conservé. */
    @Query("""
            select coalesce(c.mergedInto, c.id) from Candidate c
            where c.anonymizedAt is null and (
                  lower(concat(c.firstName, ' ', c.lastName)) like :pattern
               or lower(concat(c.lastName, ' ', c.firstName)) like :pattern
               or c.emailNormalized like :pattern
               or c.phoneNormalized like :phonePattern)
            """)
    List<UUID> matching(String pattern, String phonePattern);

    interface Match {
        UUID getCandidate();

        UUID getOther();

        String getReason();
    }

    /**
     * Doublons possibles des profils donnés : même téléphone, même fichier de CV, ou même nom et
     * même ville. Les colonnes calculées {@code name_key} et {@code city_key} ignorent casse, accents
     * et ordre des mots.
     */
    @Query(nativeQuery = true, value = """
            WITH matches AS (
                SELECT c.id AS candidate, d.id AS other, 'SAME_PHONE' AS reason
                FROM candidate c
                JOIN candidate d ON d.tenant_id = c.tenant_id AND d.phone_normalized = c.phone_normalized
                WHERE c.tenant_id = current_tenant() AND c.id IN (:ids)
                UNION ALL
                SELECT c.id, d.id, 'SAME_NAME_AND_CITY'
                FROM candidate c
                JOIN candidate d ON d.tenant_id = c.tenant_id AND d.name_key = c.name_key AND d.city_key = c.city_key
                WHERE c.tenant_id = current_tenant() AND c.id IN (:ids)
                UNION ALL
                SELECT DISTINCT c.id, d.id, 'SAME_CV'
                FROM candidate c
                JOIN candidate_document x ON x.tenant_id = c.tenant_id AND x.candidate_id = c.id AND x.kind = 'CV'
                JOIN candidate_document y ON y.tenant_id = x.tenant_id AND y.sha256 = x.sha256 AND y.kind = 'CV'
                JOIN candidate d ON d.tenant_id = y.tenant_id AND d.id = y.candidate_id
                WHERE c.tenant_id = current_tenant() AND c.id IN (:ids)
            )
            SELECT m.candidate AS candidate, m.other AS other, m.reason AS reason
            FROM matches m
            JOIN candidate c ON c.tenant_id = current_tenant() AND c.id = m.candidate
                AND c.merged_into IS NULL AND c.anonymized_at IS NULL
            JOIN candidate d ON d.tenant_id = current_tenant() AND d.id = m.other
                AND d.merged_into IS NULL AND d.anonymized_at IS NULL
            WHERE m.candidate <> m.other AND NOT EXISTS (
                SELECT 1 FROM duplicate_dismissal z
                WHERE z.tenant_id = current_tenant()
                  AND z.first_candidate_id = LEAST(m.candidate, m.other)
                  AND z.second_candidate_id = GREATEST(m.candidate, m.other))
            """)
    List<Match> possibleMatches(Collection<UUID> ids);
}

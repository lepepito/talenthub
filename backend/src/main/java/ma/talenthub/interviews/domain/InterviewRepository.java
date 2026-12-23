package ma.talenthub.interviews.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import ma.talenthub.interviews.InterviewStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface InterviewRepository extends JpaRepository<Interview, UUID> {

    List<Interview> findByApplicationIdOrderByCreatedAtDesc(UUID applicationId);

    List<Interview> findByApplicationIdAndStatusNot(UUID applicationId, InterviewStatus status);

    /** À venir ou en attente d'un créneau : liste de l'espace recruteur. */
    @Query("""
            select i from Interview i where i.status = 'PROPOSED'
               or (i.status = 'CONFIRMED' and i.endsAt > :now)
            order by i.startsAt, i.createdAt""")
    List<Interview> findPending(Instant now);

    /** Entretiens à venir à comparer avec les agendas. */
    @Query("""
            select i.id from Interview i where i.status = 'CONFIRMED' and i.endsAt > :now
              and (i.checkedAt is null or i.checkedAt < :before)""")
    List<UUID> findToCheck(Instant now, Instant before);

    List<Interview> findByIdIn(Collection<UUID> ids);

    List<Interview> findByApplicationIdInOrderByCreatedAt(Collection<UUID> applicationIds);
}

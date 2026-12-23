package ma.talenthub.interviews.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface InterviewSlotRepository extends JpaRepository<InterviewSlot, UUID> {

    List<InterviewSlot> findByInterviewIdOrderByStartsAt(UUID interviewId);

    List<InterviewSlot> findByInterviewIdIn(Collection<UUID> interviewIds);

    /** Créneaux proposés à d'autres candidats et encore en attente : réservés tant qu'ils n'ont pas choisi. */
    @Query("""
            select s from InterviewSlot s, Interview i, InterviewParticipant p
            where s.interviewId = i.id and p.interviewId = i.id
              and i.status = 'PROPOSED' and s.status = 'OFFERED' and p.mandatory = true
              and p.userId = :userId and s.startsAt < :to and s.endsAt > :from
              and (:except is null or i.id <> :except)""")
    List<InterviewSlot> findHeld(UUID userId, Instant from, Instant to, UUID except);
}

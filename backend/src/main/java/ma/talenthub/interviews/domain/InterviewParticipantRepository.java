package ma.talenthub.interviews.domain;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface InterviewParticipantRepository extends JpaRepository<InterviewParticipant, UUID> {

    List<InterviewParticipant> findByInterviewId(UUID interviewId);

    List<InterviewParticipant> findByInterviewIdIn(Collection<UUID> interviewIds);

    List<InterviewParticipant> findByUserId(UUID userId);

    /** Les participations d'une personne aux entretiens confirmés à venir. */
    @Query("""
            select p from InterviewParticipant p, Interview i
            where p.interviewId = i.id and p.userId = :userId and i.status = 'CONFIRMED' and i.endsAt > :now""")
    List<InterviewParticipant> findUpcoming(UUID userId, Instant now);

    /** Entretiens confirmés qui occupent ces personnes sur la période. */
    @Query("""
            select p from InterviewParticipant p
            where p.userId in :userIds and p.bookedFrom < :to and p.bookedTo > :from""")
    List<InterviewParticipant> findBooked(Collection<UUID> userIds, Instant from, Instant to);
}

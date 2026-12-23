package ma.talenthub.talent.domain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface ReminderRepository extends JpaRepository<Reminder, UUID> {

    List<Reminder> findTop100ByDoneAtIsNullOrderByDueOnAsc();

    List<Reminder> findTop100ByAssigneeIdAndDoneAtIsNullOrderByDueOnAsc(UUID assigneeId);

    List<Reminder> findByCandidateIdOrderByDueOnAsc(UUID candidateId);

    List<Reminder> findByCandidateIdIn(Collection<UUID> candidateIds);

    List<Reminder> findByDoneAtIsNullAndNotifiedAtIsNullAndDueOnLessThanEqual(LocalDate day);
}

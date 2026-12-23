package ma.talenthub.interviews.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface AgendaRepository extends JpaRepository<Agenda, UUID> {

    Optional<Agenda> findByUserId(UUID userId);

    List<Agenda> findByUserIdIn(Collection<UUID> userIds);
}

package ma.talenthub.compliance.domain;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
public interface AuditEventRepository extends JpaRepository<AuditEvent, UUID> {

    /** Les filtres absents (null) sont ignorés. */
    @Query("""
            select e from AuditEvent e
            where (:action is null or e.action = :action)
              and (:entityType is null or e.entityType = :entityType)
              and (:entityId is null or e.entityId = :entityId)
            """)
    Page<AuditEvent> search(String action, String entityType, UUID entityId, Pageable pageable);
}

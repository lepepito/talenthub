package ma.talenthub.billing.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    List<Invoice> findByCompanyIdOrderByPeriodStartDesc(UUID companyId);

    Optional<Invoice> findByIdAndCompanyId(UUID id, UUID companyId);

    List<Invoice> findByStatus(InvoiceStatus status);
}

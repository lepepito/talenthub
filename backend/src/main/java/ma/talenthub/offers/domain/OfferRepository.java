package ma.talenthub.offers.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.offers.OfferStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

@Transactional(readOnly = true)
interface OfferRepository extends JpaRepository<Offer, UUID> {

    boolean existsBySlug(String slug);

    long countByStatus(OfferStatus status);

    Optional<Offer> findBySlug(String slug);

    @Query("""
            select o from Offer o
            where (:status is null or o.status = :status)
              and (:managerId is null or o.managerId = :managerId)
              and (:clientId is null or o.clientId = :clientId)
              and (:pattern = '' or lower(o.title) like :pattern or lower(coalesce(o.city, '')) like :pattern
                   or lower(coalesce(o.department, '')) like :pattern)
            """)
    Page<Offer> search(OfferStatus status, UUID managerId, UUID clientId, String pattern, Pageable pageable);

    boolean existsByClientId(UUID clientId);

    List<Offer> findByStatusOrderByPublishedAtDesc(OfferStatus status);

    List<Offer> findByStatusAndClosesOnBefore(OfferStatus status, LocalDate date);
}

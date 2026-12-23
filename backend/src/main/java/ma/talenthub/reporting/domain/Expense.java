package ma.talenthub.reporting.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Une dépense de recrutement, en dirhams : annonce, cabinet, prime de cooptation… */
@Entity
@Table(name = "recruitment_expense")
class Expense extends TenantOwnedEntity {

    /** {@code null} : dépense commune à toutes les offres. */
    private UUID offerId;

    @Enumerated(EnumType.STRING)
    private ApplicationSource source;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private LocalDate spentOn;

    @Column(nullable = false, updatable = false)
    private UUID createdBy;

    protected Expense() {
    }

    Expense(UUID offerId, ApplicationSource source, String label, BigDecimal amount, LocalDate spentOn,
            UUID createdBy) {
        this.offerId = offerId;
        this.source = source;
        this.label = label;
        this.amount = amount;
        this.spentOn = spentOn;
        this.createdBy = createdBy;
    }

    UUID getOfferId() {
        return offerId;
    }

    ApplicationSource getSource() {
        return source;
    }

    String getLabel() {
        return label;
    }

    BigDecimal getAmount() {
        return amount;
    }

    LocalDate getSpentOn() {
        return spentOn;
    }

    UUID getCreatedBy() {
        return createdBy;
    }
}

package ma.talenthub.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ma.talenthub.shared.Ids;

/** Facture mensuelle : une fois émise, seul son statut change. */
@Entity
@Table(name = "invoice")
public class Invoice {

    public record View(UUID id, String number, String planCode, String planName, LocalDate periodStart,
            LocalDate periodEnd, BigDecimal amountExclTax, BigDecimal taxRate, BigDecimal taxAmount,
            BigDecimal amountInclTax, InvoiceStatus status, LocalDate issuedOn, LocalDate dueOn, LocalDate paidOn,
            String paymentReference, String cancellationReason, String billingName, String billingAddress,
            String billingTaxId, boolean overdue) {
    }

    @Id
    private UUID id = Ids.next();
    private UUID companyId;
    private String number;
    private String planCode;
    private String planName;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private BigDecimal amountExclTax;
    private BigDecimal taxRate;
    private BigDecimal taxAmount;
    private BigDecimal amountInclTax;
    @Enumerated(EnumType.STRING)
    private InvoiceStatus status;
    private LocalDate issuedOn;
    private LocalDate dueOn;
    private LocalDate paidOn;
    private String paymentReference;
    private String cancellationReason;
    private String billingName;
    private String billingAddress;
    private String billingTaxId;
    private Instant createdAt;
    @Version
    private Long version;

    protected Invoice() {
    }

    Invoice(Subscription subscription, Plan plan, String number, LocalDate periodStart, LocalDate issuedOn,
            BigDecimal taxRate, String billingName, Instant now) {
        this.companyId = subscription.getCompanyId();
        this.number = number;
        this.planCode = plan.getCode();
        this.planName = plan.getName();
        this.periodStart = periodStart;
        this.periodEnd = periodStart.plusMonths(1).minusDays(1);
        this.amountExclTax = plan.getMonthlyPrice();
        this.taxRate = taxRate;
        this.taxAmount = BillingRules.tax(amountExclTax, taxRate);
        this.amountInclTax = amountExclTax.add(taxAmount);
        this.status = InvoiceStatus.ISSUED;
        this.issuedOn = issuedOn;
        this.dueOn = issuedOn.plusDays(15);
        this.billingName = billingName;
        this.billingAddress = subscription.getBillingAddress();
        this.billingTaxId = subscription.getBillingTaxId();
        this.createdAt = now;
    }

    UUID getId() {
        return id;
    }

    UUID getCompanyId() {
        return companyId;
    }

    String getNumber() {
        return number;
    }

    String getPlanName() {
        return planName;
    }

    BigDecimal getAmountInclTax() {
        return amountInclTax;
    }

    LocalDate getDueOn() {
        return dueOn;
    }

    InvoiceStatus getStatus() {
        return status;
    }

    void paid(LocalDate on, String reference) {
        status = InvoiceStatus.PAID;
        paidOn = on;
        paymentReference = reference;
    }

    void cancel(String reason) {
        status = InvoiceStatus.CANCELLED;
        cancellationReason = reason;
    }

    View toView(LocalDate today) {
        return new View(id, number, planCode, planName, periodStart, periodEnd, amountExclTax, taxRate, taxAmount,
                amountInclTax, status, issuedOn, dueOn, paidOn, paymentReference, cancellationReason, billingName,
                billingAddress, billingTaxId, status == InvoiceStatus.ISSUED && today.isAfter(dueOn));
    }
}

package ma.talenthub.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import ma.talenthub.shared.Ids;

/**
 * Abonnement d'une entreprise. Pas de {@code @TenantId} : la console de l'éditeur les lit tous ;
 * l'isolation est assurée par la sécurité au niveau des lignes et par le filtre sur l'entreprise.
 */
@Entity
@Table(name = "subscription")
public class Subscription {

    @Id
    private UUID id = Ids.next();
    private UUID companyId;
    private String planCode;
    @Enumerated(EnumType.STRING)
    private SubscriptionStatus status;
    private LocalDate trialEndsOn;
    private LocalDate nextInvoiceOn;
    private String suspensionReason;
    private String billingName;
    private String billingAddress;
    private String billingTaxId;
    private Instant createdAt;
    @Version
    private Long version;

    protected Subscription() {
    }

    static Subscription trial(UUID companyId, String planCode, LocalDate trialEndsOn, Instant now) {
        Subscription subscription = new Subscription();
        subscription.companyId = companyId;
        subscription.planCode = planCode;
        subscription.status = SubscriptionStatus.TRIAL;
        subscription.trialEndsOn = trialEndsOn;
        subscription.createdAt = now;
        return subscription;
    }

    UUID getId() {
        return id;
    }

    UUID getCompanyId() {
        return companyId;
    }

    String getPlanCode() {
        return planCode;
    }

    SubscriptionStatus getStatus() {
        return status;
    }

    LocalDate getTrialEndsOn() {
        return trialEndsOn;
    }

    LocalDate getNextInvoiceOn() {
        return nextInvoiceOn;
    }

    String getSuspensionReason() {
        return suspensionReason;
    }

    String getBillingName() {
        return billingName;
    }

    String getBillingAddress() {
        return billingAddress;
    }

    String getBillingTaxId() {
        return billingTaxId;
    }

    boolean trialExpired(LocalDate today) {
        return status == SubscriptionStatus.TRIAL && trialEndsOn != null && today.isAfter(trialEndsOn);
    }

    /** Choix d'un forfait par l'entreprise : la facturation commence à la fin de l'essai. */
    void choose(String planCode, LocalDate today) {
        if (status == SubscriptionStatus.TRIAL) {
            status = SubscriptionStatus.ACTIVE;
            nextInvoiceOn = BillingRules.firstInvoiceDate(today, trialEndsOn);
        }
        this.planCode = planCode;
    }

    void changePlan(String planCode) {
        this.planCode = planCode;
    }

    void suspend(String reason) {
        status = SubscriptionStatus.SUSPENDED;
        suspensionReason = reason;
    }

    /** Les mois de suspension ne sont pas facturés. */
    void reactivate(LocalDate today) {
        status = SubscriptionStatus.ACTIVE;
        suspensionReason = null;
        LocalDate start = BillingRules.firstInvoiceDate(today, null);
        if (nextInvoiceOn == null || nextInvoiceOn.isBefore(start)) {
            nextInvoiceOn = start;
        }
    }

    void extendTrial(LocalDate until) {
        status = SubscriptionStatus.TRIAL;
        suspensionReason = null;
        trialEndsOn = until;
        nextInvoiceOn = null;
    }

    void invoicedUntil(LocalDate next) {
        nextInvoiceOn = next;
    }

    void billingDetails(String name, String address, String taxId) {
        this.billingName = name;
        this.billingAddress = address;
        this.billingTaxId = taxId;
    }
}

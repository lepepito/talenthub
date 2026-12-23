package ma.talenthub.billing.domain;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Abonnement de l'entreprise courante. La console de l'éditeur appelle les mêmes méthodes après
 * s'être placée dans l'entreprise visée.
 */
@Service
@Transactional
public class SubscriptionService {

    public record Usage(long offers, long users, long applications) {
    }

    public record Details(UUID id, String planCode, SubscriptionStatus status, LocalDate trialEndsOn,
            boolean trialExpired, LocalDate nextInvoiceOn, String suspensionReason, String billingName,
            String billingAddress, String billingTaxId) {
    }

    public record Overview(Details subscription, Plan.View plan, Usage usage, List<Plan.View> plans) {
    }

    /** Décision de l'éditeur ; les champs nuls ne changent rien. */
    public record Adjustment(String planCode, SubscriptionStatus status, LocalDate trialEndsOn, String reason) {
    }

    public record PlanChange(String name, Integer maxActiveOffers, Integer maxUsers, Integer maxMonthlyApplications,
            BigDecimal monthlyPrice, boolean active) {
    }

    private final SubscriptionRepository subscriptions;
    private final PlanRepository plans;
    private final InvoiceRepository invoices;
    private final InvoiceNumbers numbers;
    private final UsageMeter meter;
    private final CompanyDirectory companies;
    private final BillingNotifier notifier;
    private final BillingProperties properties;
    private final AuditTrail audit;
    private final Clock clock;

    SubscriptionService(SubscriptionRepository subscriptions, PlanRepository plans, InvoiceRepository invoices,
            InvoiceNumbers numbers, UsageMeter meter, CompanyDirectory companies, BillingNotifier notifier,
            BillingProperties properties, AuditTrail audit, Clock clock) {
        this.subscriptions = subscriptions;
        this.plans = plans;
        this.invoices = invoices;
        this.numbers = numbers;
        this.meter = meter;
        this.companies = companies;
        this.notifier = notifier;
        this.properties = properties;
        this.audit = audit;
        this.clock = clock;
    }

    /** Essai gratuit d'une nouvelle entreprise, dans la transaction de son inscription. */
    void startTrial(UUID companyId) {
        subscriptions.save(Subscription.trial(companyId, properties.trialPlan(),
                meter.today().plusDays(properties.trialDays()), clock.instant()));
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        Subscription subscription = current();
        return new Overview(details(subscription, meter.today()),
                plans.findById(subscription.getPlanCode()).orElseThrow().toView(), usage(),
                plans.findAllByOrderByPositionAsc().stream()
                        .filter(p -> p.isActive() || p.getCode().equals(subscription.getPlanCode()))
                        .map(Plan::toView)
                        .toList());
    }

    @Transactional(readOnly = true)
    public Usage usage() {
        return new Usage(meter.current(Metric.OFFERS), meter.current(Metric.USERS),
                meter.current(Metric.APPLICATIONS));
    }

    public Overview choosePlan(String code) {
        Plan plan = plans.findById(code)
                .filter(Plan::isActive)
                .orElseThrow(() -> ApiException.badRequest("plan.unknown", "Forfait inconnu"));
        Subscription subscription = locked();
        if (subscription.getStatus() == SubscriptionStatus.SUSPENDED) {
            throw ApiException.conflict("subscription.suspended",
                    "L'abonnement est suspendu : contactez l'équipe TalentHub");
        }
        if (exceeds(plan, Metric.OFFERS) || exceeds(plan, Metric.USERS)) {
            throw ApiException.conflict("subscription.usage_exceeds_plan",
                    "Clôturez des offres ou désactivez des comptes avant de passer à ce forfait");
        }
        String from = subscription.getPlanCode();
        subscription.choose(code, meter.today());
        audit.record("subscription.plan_chosen", "subscription", subscription.getId(),
                Map.of("from", from, "to", code));
        return overview();
    }

    private boolean exceeds(Plan plan, Metric metric) {
        Integer limit = plan.limit(metric);
        return limit != null && meter.current(metric) > limit;
    }

    public Overview updateBilling(String name, String address, String taxId) {
        Subscription subscription = locked();
        subscription.billingDetails(blankToNull(name), blankToNull(address), blankToNull(taxId));
        audit.record("subscription.billing_updated", "subscription", subscription.getId());
        return overview();
    }

    @Transactional(readOnly = true)
    public List<Invoice.View> invoices() {
        LocalDate today = meter.today();
        return invoices.findByCompanyIdOrderByPeriodStartDesc(TenantContext.require()).stream()
                .map(invoice -> invoice.toView(today))
                .toList();
    }

    @Transactional(readOnly = true)
    public Invoice.View invoice(UUID id) {
        return requireInvoice(id).toView(meter.today());
    }

    /** Décision de l'éditeur : changer de forfait, prolonger l'essai, suspendre ou rétablir. */
    public Overview adjust(Adjustment adjustment) {
        Subscription subscription = locked();
        Map<String, Object> changes = new LinkedHashMap<>();
        if (adjustment.planCode() != null && !adjustment.planCode().equals(subscription.getPlanCode())) {
            if (!plans.existsById(adjustment.planCode())) {
                throw ApiException.badRequest("plan.unknown", "Forfait inconnu");
            }
            subscription.changePlan(adjustment.planCode());
            changes.put("plan", adjustment.planCode());
        }
        if (adjustment.status() == SubscriptionStatus.TRIAL) {
            if (adjustment.trialEndsOn() == null || adjustment.trialEndsOn().isBefore(meter.today())) {
                throw ApiException.badRequest("subscription.trial_date", "Indiquez une date de fin d'essai à venir");
            }
            subscription.extendTrial(adjustment.trialEndsOn());
            changes.put("status", "TRIAL");
            changes.put("trialEndsOn", adjustment.trialEndsOn().toString());
        } else if (adjustment.status() != null && adjustment.status() != subscription.getStatus()) {
            if (adjustment.status() == SubscriptionStatus.SUSPENDED) {
                subscription.suspend(adjustment.reason());
            } else {
                subscription.reactivate(meter.today());
            }
            changes.put("status", adjustment.status().name());
        }
        changes.put("reason", adjustment.reason());
        audit.record("subscription.adjusted", "subscription", subscription.getId(), changes);
        return overview();
    }

    public Invoice.View markPaid(UUID id, LocalDate paidOn, String reference) {
        Invoice invoice = requireInvoice(id);
        requireIssued(invoice);
        if (paidOn.isAfter(meter.today())) {
            throw ApiException.badRequest("invoice.paid_in_future", "La date de paiement est à venir");
        }
        invoice.paid(paidOn, blankToNull(reference));
        audit.record("invoice.paid", "invoice", id, Map.of("number", invoice.getNumber()));
        return invoice.toView(meter.today());
    }

    public Invoice.View cancel(UUID id, String reason) {
        Invoice invoice = requireInvoice(id);
        requireIssued(invoice);
        invoice.cancel(reason);
        audit.record("invoice.cancelled", "invoice", id, Map.of("number", invoice.getNumber()));
        return invoice.toView(meter.today());
    }

    /** Émet les factures arrivées à échéance (une par mois écoulé). Sans effet si rien n'est dû. */
    public List<String> issueDueInvoices() {
        Subscription subscription = locked();
        LocalDate today = meter.today();
        List<String> issued = new ArrayList<>();
        if (subscription.getStatus() != SubscriptionStatus.ACTIVE || subscription.getNextInvoiceOn() == null) {
            return issued;
        }
        Plan plan = plans.findById(subscription.getPlanCode()).orElseThrow();
        while (!subscription.getNextInvoiceOn().isAfter(today)) {
            LocalDate start = subscription.getNextInvoiceOn();
            if (plan.getMonthlyPrice().signum() > 0) {
                String name = subscription.getBillingName() != null ? subscription.getBillingName()
                        : companies.get(subscription.getCompanyId()).name();
                Invoice invoice = invoices.save(new Invoice(subscription, plan, numbers.next(today.getYear()), start,
                        today, properties.vatRate(), name, clock.instant()));
                audit.record("invoice.issued", "invoice", invoice.getId(), Map.of("number", invoice.getNumber()));
                notifier.invoiceIssued(invoice);
                issued.add(invoice.getNumber());
            }
            subscription.invoicedUntil(start.plusMonths(1));
        }
        return issued;
    }

    /** Console de l'éditeur (entreprise courante : PLATFORM) : les abonnements de toutes les entreprises. */
    @Transactional(readOnly = true)
    public Map<UUID, Details> allSubscriptions() {
        LocalDate today = meter.today();
        return subscriptions.findAll().stream()
                .collect(Collectors.toMap(Subscription::getCompanyId, s -> details(s, today)));
    }

    /** Montant restant à encaisser par entreprise, pour la console. */
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> unpaidByCompany() {
        return invoices.findByStatus(InvoiceStatus.ISSUED).stream()
                .collect(Collectors.toMap(Invoice::getCompanyId, Invoice::getAmountInclTax, BigDecimal::add));
    }

    @Transactional(readOnly = true)
    public List<Plan.View> plans() {
        return plans.findAllByOrderByPositionAsc().stream().map(Plan::toView).toList();
    }

    public Plan.View updatePlan(String code, PlanChange change) {
        Plan plan = plans.findById(code)
                .orElseThrow(() -> ApiException.notFound("plan.unknown", "Forfait inconnu"));
        plan.update(change.name().strip(), change.maxActiveOffers(), change.maxUsers(),
                change.maxMonthlyApplications(), change.monthlyPrice(), change.active());
        audit.record("plan.updated", "plan", null, Map.of("code", code, "price", change.monthlyPrice().toString()));
        return plan.toView();
    }

    private Subscription current() {
        return subscriptions.findByCompanyId(TenantContext.require()).orElseThrow(SubscriptionService::missing);
    }

    private Subscription locked() {
        return subscriptions.lock(TenantContext.require()).orElseThrow(SubscriptionService::missing);
    }

    private Invoice requireInvoice(UUID id) {
        return invoices.findByIdAndCompanyId(id, TenantContext.require())
                .orElseThrow(() -> ApiException.notFound("invoice.not_found", "Facture introuvable"));
    }

    private static void requireIssued(Invoice invoice) {
        if (invoice.getStatus() != InvoiceStatus.ISSUED) {
            throw ApiException.conflict("invoice.not_open", "Cette facture est déjà réglée ou annulée");
        }
    }

    private static Details details(Subscription s, LocalDate today) {
        return new Details(s.getId(), s.getPlanCode(), s.getStatus(), s.getTrialEndsOn(), s.trialExpired(today),
                s.getNextInvoiceOn(), s.getSuspensionReason(), s.getBillingName(), s.getBillingAddress(),
                s.getBillingTaxId());
    }

    private static ApiException missing() {
        return ApiException.notFound("subscription.not_found", "Aucun abonnement");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

package ma.talenthub.billing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import ma.talenthub.billing.domain.Invoice;
import ma.talenthub.billing.domain.Plan;
import ma.talenthub.billing.domain.SubscriptionService;
import ma.talenthub.billing.domain.SubscriptionStatus;
import ma.talenthub.compliance.ComplianceOverview;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import ma.talenthub.shared.web.PageResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Console de l'administrateur du service : entreprises clientes, forfaits, abonnements, factures et
 * conformité. Il ne voit aucune donnée de candidat ; chaque décision est journalisée chez l'entreprise
 * concernée et chez l'éditeur.
 */
@RestController
@Profile("api")
@RequestMapping("/api/v1/platform")
@Tag(name = "Console de l'éditeur")
@PreAuthorize("hasRole('SERVICE_ADMIN')")
class PlatformController {

    record CompanyRow(UUID id, String name, String slug, CompanyType type, String planCode,
            SubscriptionStatus status, LocalDate trialEndsOn, boolean trialExpired,
            SubscriptionService.Usage usage, BigDecimal unpaid) {
    }

    record CompanyDetail(CompanyView company, SubscriptionService.Overview subscription, List<Invoice.View> invoices,
            ComplianceOverview.Summary compliance) {
    }

    record Adjustment(@Size(max = 20) String planCode, SubscriptionStatus status, LocalDate trialEndsOn,
            @NotBlank @Size(max = 500) String reason) {
    }

    record Payment(@NotNull LocalDate paidOn, @Size(max = 120) String reference) {
    }

    record Cancellation(@NotBlank @Size(max = 500) String reason) {
    }

    record PlanUpdate(@NotBlank @Size(max = 60) String name, @Min(1) Integer maxActiveOffers,
            @Min(1) Integer maxUsers, @Min(1) Integer maxMonthlyApplications,
            @NotNull @DecimalMin("0") @Digits(integer = 8, fraction = 2) BigDecimal monthlyPrice,
            boolean active) {
    }

    private final CompanyDirectory companies;
    private final SubscriptionService subscriptions;
    private final ComplianceOverview compliance;
    private final TenantScope tenants;
    private final AuditTrail audit;

    PlatformController(CompanyDirectory companies, SubscriptionService subscriptions, ComplianceOverview compliance,
            TenantScope tenants, AuditTrail audit) {
        this.companies = companies;
        this.subscriptions = subscriptions;
        this.compliance = compliance;
        this.tenants = tenants;
        this.audit = audit;
    }

    @GetMapping("/companies")
    PageResponse<CompanyRow> list(@RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) SubscriptionStatus status, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        String pattern = query.strip().toLowerCase(Locale.ROOT);
        Map<UUID, SubscriptionService.Details> all = subscriptions.allSubscriptions();
        Map<UUID, BigDecimal> unpaid = subscriptions.unpaidByCompany();
        List<CompanyView> found = companies.clients().stream()
                .filter(c -> pattern.isEmpty() || c.name().toLowerCase(Locale.ROOT).contains(pattern))
                .filter(c -> status == null || (all.containsKey(c.id()) && all.get(c.id()).status() == status))
                .toList();
        var pageable = (PageRequest) PageResponse.request(page, size, Sort.unsorted());
        int from = (int) Math.min(pageable.getOffset(), found.size());
        var slice = found.subList(from, Math.min(from + pageable.getPageSize(), found.size()));
        // L'utilisation n'est comptée que pour la page affichée, chaque entreprise dans son contexte.
        Map<UUID, SubscriptionService.Usage> usage = new LinkedHashMap<>();
        slice.forEach(c -> usage.put(c.id(), tenants.execute(c.id(), subscriptions::usage)));
        return PageResponse.of(new PageImpl<>(slice, pageable, found.size()), company -> {
            SubscriptionService.Details subscription = all.get(company.id());
            return new CompanyRow(company.id(), company.name(), company.slug(), company.type(),
                    subscription == null ? null : subscription.planCode(),
                    subscription == null ? null : subscription.status(),
                    subscription == null ? null : subscription.trialEndsOn(),
                    subscription != null && subscription.trialExpired(), usage.get(company.id()),
                    unpaid.getOrDefault(company.id(), BigDecimal.ZERO));
        });
    }

    @GetMapping("/companies/{companyId}")
    CompanyDetail detail(@PathVariable UUID companyId) {
        CompanyView company = client(companyId);
        return tenants.execute(companyId, () -> new CompanyDetail(company, subscriptions.overview(),
                subscriptions.invoices(), compliance.summary()));
    }

    @PutMapping("/companies/{companyId}/subscription")
    SubscriptionService.Overview adjust(@PathVariable UUID companyId, @Valid @RequestBody Adjustment request) {
        return decide(companyId, "platform.subscription_adjusted", () -> subscriptions.adjust(
                new SubscriptionService.Adjustment(request.planCode(), request.status(), request.trialEndsOn(),
                        request.reason().strip())));
    }

    @PostMapping("/companies/{companyId}/invoices/{invoiceId}/payment")
    Invoice.View paid(@PathVariable UUID companyId, @PathVariable UUID invoiceId,
            @Valid @RequestBody Payment request) {
        return decide(companyId, "platform.invoice_paid",
                () -> subscriptions.markPaid(invoiceId, request.paidOn(), request.reference()));
    }

    @PostMapping("/companies/{companyId}/invoices/{invoiceId}/cancel")
    Invoice.View cancel(@PathVariable UUID companyId, @PathVariable UUID invoiceId,
            @Valid @RequestBody Cancellation request) {
        return decide(companyId, "platform.invoice_cancelled",
                () -> subscriptions.cancel(invoiceId, request.reason().strip()));
    }

    @GetMapping("/plans")
    List<Plan.View> plans() {
        return subscriptions.plans();
    }

    @PutMapping("/plans/{code}")
    Plan.View updatePlan(@PathVariable String code, @Valid @RequestBody PlanUpdate request) {
        return subscriptions.updatePlan(code, new SubscriptionService.PlanChange(request.name(),
                request.maxActiveOffers(), request.maxUsers(), request.maxMonthlyApplications(),
                request.monthlyPrice(), request.active()));
    }

    /** Décision dans l'entreprise visée, puis inscrite aussi au journal de l'éditeur. */
    private <T> T decide(UUID companyId, String action, Supplier<T> decision) {
        client(companyId);
        T result = tenants.execute(companyId, decision);
        audit.record(action, "company", companyId);
        return result;
    }

    /** Une entreprise cliente : l'éditeur lui-même n'a pas d'abonnement. */
    private CompanyView client(UUID companyId) {
        CompanyView company = companies.get(companyId);
        if (company.type() == CompanyType.PLATFORM) {
            throw ApiException.notFound("company.not_found", "Entreprise introuvable");
        }
        return company;
    }
}

package ma.talenthub.billing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.billing.domain.Invoice;
import ma.talenthub.billing.domain.SubscriptionService;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Abonnement de l'entreprise, géré par son administrateur. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/subscription")
@Tag(name = "Abonnement")
@PreAuthorize("hasRole('COMPANY_ADMIN')")
class SubscriptionController {

    record PlanChoice(@NotBlank @Size(max = 20) String planCode) {
    }

    record BillingDetails(@Size(max = 160) String name, @Size(max = 500) String address,
            @Size(max = 40) String taxId) {
    }

    private final SubscriptionService subscriptions;

    SubscriptionController(SubscriptionService subscriptions) {
        this.subscriptions = subscriptions;
    }

    @GetMapping
    SubscriptionService.Overview overview() {
        return subscriptions.overview();
    }

    @PutMapping("/plan")
    SubscriptionService.Overview choose(@Valid @RequestBody PlanChoice request) {
        return subscriptions.choosePlan(request.planCode());
    }

    @PutMapping("/billing")
    SubscriptionService.Overview billing(@Valid @RequestBody BillingDetails request) {
        return subscriptions.updateBilling(request.name(), request.address(), request.taxId());
    }

    @GetMapping("/invoices")
    List<Invoice.View> invoices() {
        return subscriptions.invoices();
    }

    @GetMapping("/invoices/{id}")
    Invoice.View invoice(@PathVariable UUID id) {
        return subscriptions.invoice(id);
    }
}

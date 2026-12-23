package ma.talenthub.offers.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.offers.domain.ApprovalService;
import ma.talenthub.offers.domain.Approvals;
import ma.talenthub.offers.domain.Approvals.RuleInput;
import ma.talenthub.offers.domain.OfferService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Validation des offres")
class ApprovalController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record RuleList(@NotNull @Size(max = 5) List<@Valid @NotNull RuleInput> steps) {
    }

    record Decision(boolean approve, @Size(max = 1000) String comment) {
    }

    private final ApprovalService approvals;
    private final OfferService offers;

    ApprovalController(ApprovalService approvals, OfferService offers) {
        this.approvals = approvals;
        this.offers = offers;
    }

    @GetMapping("/offer-approval-rules")
    @PreAuthorize(WRITE)
    List<Approvals.Rule> rules() {
        return approvals.rules();
    }

    @PutMapping("/offer-approval-rules")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    List<Approvals.Rule> save(@Valid @RequestBody RuleList body) {
        return approvals.saveRules(body.steps());
    }

    @GetMapping("/offers/{id}/approval")
    Approvals.OfferState state(@PathVariable UUID id, CurrentUser current) {
        return offers.approvalState(id, current);
    }

    @PostMapping("/offers/{id}/approval")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(WRITE)
    Approvals.ApprovalView request(@PathVariable UUID id, @Valid @RequestBody Approvals.RequestInput input,
            CurrentUser current) {
        return offers.requestApproval(id, input, current);
    }

    @DeleteMapping("/offers/{id}/approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void cancel(@PathVariable UUID id) {
        offers.cancelApproval(id);
    }

    @GetMapping("/approvals")
    List<Approvals.Pending> waiting(CurrentUser current) {
        return approvals.waitingFor(current);
    }

    @GetMapping("/approvals/{id}")
    Approvals.Detail detail(@PathVariable UUID id, CurrentUser current) {
        return approvals.detail(id, current);
    }

    @PostMapping("/approvals/{id}/decision")
    Approvals.ApprovalView decide(@PathVariable UUID id, @Valid @RequestBody Decision decision, CurrentUser current) {
        return approvals.decide(id, decision.approve(), decision.comment(), current);
    }
}

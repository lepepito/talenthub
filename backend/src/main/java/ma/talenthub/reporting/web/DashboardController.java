package ma.talenthub.reporting.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.reporting.domain.DashboardService;
import ma.talenthub.reporting.domain.DashboardViews;
import ma.talenthub.reporting.domain.ExpenseService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Tableaux de bord et dépenses de recrutement. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Pilotage")
class DashboardController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record ExpenseRequest(UUID offerId, ApplicationSource source, @NotBlank @Size(max = 120) String label,
            @NotNull @DecimalMin("0.01") @DecimalMax("9999999999.99") @Digits(integer = 10, fraction = 2)
            BigDecimal amount,
            @NotNull LocalDate spentOn) {
    }

    private final DashboardService dashboards;
    private final ExpenseService expenses;

    DashboardController(DashboardService dashboards, ExpenseService expenses) {
        this.dashboards = dashboards;
        this.expenses = expenses;
    }

    /** Sans dates : les 90 derniers jours. */
    @GetMapping("/dashboard")
    DashboardViews.Dashboard dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID offerId, CurrentUser user) {
        return dashboards.build(from, to, offerId, user);
    }

    @GetMapping("/expenses")
    @PreAuthorize(WRITE)
    List<ExpenseService.ExpenseView> expenses(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID offerId) {
        return expenses.list(from, to, offerId);
    }

    @PostMapping("/expenses")
    @PreAuthorize(WRITE)
    @ResponseStatus(HttpStatus.CREATED)
    ExpenseService.ExpenseView create(@Valid @RequestBody ExpenseRequest request, CurrentUser user) {
        return expenses.create(new ExpenseService.Input(request.offerId(), request.source(), request.label(),
                request.amount(), request.spentOn()), user);
    }

    @DeleteMapping("/expenses/{id}")
    @PreAuthorize(WRITE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        expenses.delete(id);
    }
}

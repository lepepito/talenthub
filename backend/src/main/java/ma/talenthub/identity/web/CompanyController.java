package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.domain.CompanyService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Entreprise")
class CompanyController {

    record UpdateCompanyRequest(@NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "fr|ar|en") String defaultLocale, @NotBlank @Size(max = 60) String timezone,
            @NotBlank @Pattern(regexp = "#[0-9A-Fa-f]{6}") String brandColor,
            @Size(max = 190) @Pattern(regexp = "^$|^(?=.{4,190}$)([a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$") String careerDomain,
            @Size(max = 2000) String careerIntro, @Min(1) @Max(60) int retentionMonths) {
    }

    private final CompanyService companies;

    CompanyController(CompanyService companies) {
        this.companies = companies;
    }

    @GetMapping("/company")
    CompanyView get(CurrentUser current) {
        return companies.get(current.tenantId());
    }

    @PutMapping("/company")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    CompanyView update(@Valid @RequestBody UpdateCompanyRequest request) {
        return companies.update(new CompanyService.UpdateCompany(request.name(), request.defaultLocale(),
                request.timezone(), request.brandColor(), request.careerDomain(), request.careerIntro(),
                request.retentionMonths()));
    }

    /** Console de l'éditeur : liste des entreprises clientes. */
    @GetMapping("/platform/companies")
    @PreAuthorize("hasRole('SERVICE_ADMIN')")
    List<CompanyView> allClients() {
        return companies.clients();
    }
}

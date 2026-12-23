package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.domain.CompanyService;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Entreprise")
class CompanyController {

    record UpdateCompanyRequest(@NotBlank @Size(max = 120) String name,
            @NotBlank @Pattern(regexp = "fr|ar|en") String defaultLocale, @NotBlank @Size(max = 60) String timezone,
            @NotBlank @Pattern(regexp = "#[0-9A-Fa-f]{6}") String brandColor,
            @Size(max = 190) @Pattern(regexp = "^$|^(?=.{4,190}$)([a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$") String careerDomain,
            @Size(max = 2000) String careerIntro, @Min(1) @Max(60) int retentionMonths,
            @Size(max = 3) List<@Pattern(regexp = "fr|ar|en") String> careerLocales,
            @Size(max = 3) Map<@Pattern(regexp = "fr|ar|en") String, @Size(max = 2000) String> careerTranslations) {
    }

    record Site(String url) {
    }

    private final CompanyService companies;
    private final Uploads uploads;
    private final UrlProperties urls;

    CompanyController(CompanyService companies, Uploads uploads, UrlProperties urls) {
        this.companies = companies;
        this.uploads = uploads;
        this.urls = urls;
    }

    @GetMapping("/company")
    CompanyView get(CurrentUser current) {
        return companies.get(current.tenantId());
    }

    /** Adresse publique du site carrière, pour les liens de l'espace recruteur. */
    @GetMapping("/company/site")
    Site site(CurrentUser current) {
        CompanyView company = companies.get(current.tenantId());
        return new Site(company.careerDomain() != null
                ? "https://" + company.careerDomain()
                : urls.careers() + "/" + company.slug());
    }

    @PutMapping("/company")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    CompanyView update(@Valid @RequestBody UpdateCompanyRequest request) {
        return companies.update(new CompanyService.UpdateCompany(request.name(), request.defaultLocale(),
                request.timezone(), request.brandColor(), request.careerDomain(), request.careerIntro(),
                request.retentionMonths(), request.careerLocales(), request.careerTranslations()));
    }

    @PutMapping(path = "/company/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    CompanyView replaceLogo(@RequestPart(name = "logo", required = false) MultipartFile logo) {
        // Pas de SVG : un fichier qui peut contenir des scripts.
        return companies.replaceLogo(uploads.check(logo, Set.of(DocumentType.PNG, DocumentType.JPEG)));
    }

    @DeleteMapping("/company/logo")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    CompanyView removeLogo() {
        return companies.removeLogo();
    }

    /** Console de l'éditeur : liste des entreprises clientes. */
    @GetMapping("/platform/companies")
    @PreAuthorize("hasRole('SERVICE_ADMIN')")
    List<CompanyView> allClients() {
        return companies.clients();
    }
}

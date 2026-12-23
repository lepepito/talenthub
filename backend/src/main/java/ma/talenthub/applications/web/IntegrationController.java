package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ma.talenthub.applications.domain.ApplicationRequest;
import ma.talenthub.applications.domain.ApplyService;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.IntegrationClient;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * API des partenaires (A4). Les offres ouvertes se lisent dans le flux public
 * {@code /api/v1/public/companies/{entreprise}/feed.json} ; les candidatures s'envoient ici.
 */
@RestController
@Profile("api")
@RequestMapping("/api/v1/integrations")
@Tag(name = "Intégrations")
class IntegrationController {

    record Me(String partner, String channel, String company) {
    }

    private final CompanyDirectory companies;
    private final ApplyService applications;
    private final Uploads uploads;
    private final TenantScope tenantScope;

    IntegrationController(CompanyDirectory companies, ApplyService applications, Uploads uploads,
            TenantScope tenantScope) {
        this.companies = companies;
        this.applications = applications;
        this.uploads = uploads;
        this.tenantScope = tenantScope;
    }

    /** Permet au partenaire de vérifier sa clé. */
    @GetMapping("/me")
    Me me(@AuthenticationPrincipal IntegrationClient partner) {
        return new Me(partner.name(), partner.channel(), companies.get(partner.tenantId()).slug());
    }

    /**
     * Le partenaire atteste avoir recueilli l'accord du candidat ({@code consent}). Comme sur le site
     * carrière, la réponse ne dit pas si la personne avait déjà postulé.
     */
    @PostMapping(path = "/offers/{offer}/applications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void apply(@PathVariable("offer") String offerSlug, @Valid @RequestPart("application") ApplicationRequest request,
            @RequestPart(name = "cv", required = false) MultipartFile cv,
            @AuthenticationPrincipal IntegrationClient partner) {
        CompanyView company = companies.get(partner.tenantId());
        Uploads.Upload upload = uploads.check(cv, DocumentType.CV_TYPES);
        tenantScope.run(company.id(), () -> applications.applyFromPartner(company, offerSlug, request, upload, partner));
    }
}

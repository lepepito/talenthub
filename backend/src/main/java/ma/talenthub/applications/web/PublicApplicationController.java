package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import ma.talenthub.applications.domain.ApplicationRequest;
import ma.talenthub.applications.domain.ApplyService;
import ma.talenthub.applications.domain.TrackingLinks;
import ma.talenthub.applications.domain.TrackingService;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.ratelimit.RateLimitProperties;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Candidature et suivi, sans compte. */
@RestController
@Profile("api")
@Tag(name = "Site carrière")
class PublicApplicationController {

    private final CompanyDirectory companies;
    private final ApplyService applications;
    private final TrackingService tracking;
    private final TrackingLinks links;
    private final Uploads uploads;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;
    private final RateLimitProperties limits;

    PublicApplicationController(CompanyDirectory companies, ApplyService applications, TrackingService tracking,
            TrackingLinks links, Uploads uploads, TenantScope tenantScope, RateLimiter limiter,
            RateLimitProperties limits) {
        this.companies = companies;
        this.applications = applications;
        this.tracking = tracking;
        this.links = links;
        this.uploads = uploads;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
        this.limits = limits;
    }

    /** La réponse ne dit pas si la personne avait déjà postulé : le lien de suivi part par e-mail. */
    @PostMapping(path = "/api/v1/public/companies/{company}/offers/{offer}/applications",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    void apply(@PathVariable("company") String slug, @PathVariable("offer") String offerSlug,
            @Valid @RequestPart("application") ApplicationRequest request,
            @RequestPart(name = "cv", required = false) MultipartFile cv, HttpServletRequest http) {
        if (request.website() != null && !request.website().isBlank()) {
            return;
        }
        limiter.require("apply:ip:" + http.getRemoteAddr(), limits.applicationsPerIpPerHour(), Duration.ofHours(1));
        CompanyView company = companies.findBySlug(slug)
                .orElseThrow(() -> ApiException.notFound("company.not_found", "Entreprise introuvable"));
        // Contrôle du fichier avant la transaction : l'antivirus peut prendre quelques secondes.
        Uploads.Upload upload = uploads.check(cv, DocumentType.CV_TYPES);
        tenantScope.run(company.id(), () -> applications.apply(company, offerSlug, request, upload));
    }

    @GetMapping("/api/v1/public/tracking/{token}")
    TrackingService.TrackingView track(@PathVariable String token) {
        TrackingLinks.Reference reference = require(token);
        return tenantScope.execute(reference.tenantId(), () -> tracking.track(reference));
    }

    @PostMapping("/api/v1/public/tracking/{token}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@PathVariable String token) {
        TrackingLinks.Reference reference = require(token);
        tenantScope.run(reference.tenantId(), () -> tracking.withdraw(reference));
    }

    record DataLinkRequest(@NotNull DataRights.Request request) {
    }

    /** Le lien de suivi ne suffit pas : la copie et la suppression se confirment par e-mail. */
    @PostMapping("/api/v1/public/tracking/{token}/data-link")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void dataLink(@PathVariable String token, @Valid @RequestBody DataLinkRequest body, HttpServletRequest http) {
        TrackingLinks.Reference reference = require(token);
        limiter.require("data-link:ip:" + http.getRemoteAddr(), 10, Duration.ofHours(1));
        limiter.require("data-link:application:" + reference.applicationId(), 3, Duration.ofHours(1));
        tenantScope.run(reference.tenantId(), () -> tracking.requestData(reference, body.request()));
    }

    @PostMapping("/api/v1/public/tracking/{token}/talent-pool/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leaveTalentPool(@PathVariable String token) {
        TrackingLinks.Reference reference = require(token);
        tenantScope.run(reference.tenantId(), () -> tracking.leaveTalentPool(reference));
    }

    private TrackingLinks.Reference require(String token) {
        return links.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
    }
}

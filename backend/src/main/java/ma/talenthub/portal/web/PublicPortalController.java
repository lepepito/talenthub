package ma.talenthub.portal.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import ma.talenthub.applications.CandidateApplication;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.portal.domain.PortalService;
import ma.talenthub.shared.Emails;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Espace candidat d'une entreprise. La session voyage dans son propre en-tête : l'en-tête
 * Authorization est réservé aux comptes de l'entreprise.
 */
@RestController
@Profile("api")
@Tag(name = "Espace candidat")
@RequestMapping("/api/v1/public/companies/{company}/portal")
class PublicPortalController {

    private static final String SESSION = "X-Candidate-Session";

    record LinkRequest(@NotBlank @Email @Size(max = 254) String email, @Pattern(regexp = "fr|ar|en") String locale) {
    }

    record SessionRequest(@NotBlank @Size(max = 100) String token) {
    }

    record ProfileRequest(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @Size(max = 40) @Pattern(regexp = "[0-9+ ().-]*") String phone,
            @Size(max = 80) String city,
            @Pattern(regexp = "fr|ar|en") String locale) {
    }

    record DataLinkRequest(@NotNull DataRights.Request request) {
    }

    private final PortalService portal;
    private final CompanyDirectory companies;
    private final Uploads uploads;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;

    PublicPortalController(PortalService portal, CompanyDirectory companies, Uploads uploads,
            TenantScope tenantScope, RateLimiter limiter) {
        this.portal = portal;
        this.companies = companies;
        this.uploads = uploads;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
    }

    /** La réponse est la même que la personne soit connue ou non. */
    @PostMapping("/links")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void link(@PathVariable("company") String slug, @Valid @RequestBody LinkRequest body, HttpServletRequest http) {
        UUID tenant = company(slug).id();
        limiter.require("portal-link:ip:" + http.getRemoteAddr(), 20, Duration.ofHours(1));
        limiter.require("portal-link:email:" + tenant + ":" + Emails.normalize(body.email()), 5, Duration.ofHours(1));
        tenantScope.run(tenant, () -> portal.sendLink(body.email(), body.locale()));
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    PortalService.Session open(@PathVariable("company") String slug, @Valid @RequestBody SessionRequest body,
            HttpServletRequest http) {
        limiter.require("portal-session:ip:" + http.getRemoteAddr(), 30, Duration.ofHours(1));
        return inCompany(slug, () -> portal.open(body.token()));
    }

    @DeleteMapping("/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void close(@PathVariable("company") String slug, @RequestHeader(SESSION) String session) {
        run(slug, () -> portal.close(session));
    }

    @GetMapping("/me")
    PortalService.Profile profile(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session) {
        return inCompany(slug, () -> portal.profile(session));
    }

    @PutMapping("/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable("company") String slug, @RequestHeader(name = SESSION, required = false) String session,
            @Valid @RequestBody ProfileRequest body) {
        run(slug, () -> portal.update(session, body.firstName(), body.lastName(), body.phone(), body.city(),
                body.locale()));
    }

    @PostMapping(path = "/me/cv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    void addCv(@PathVariable("company") String slug, @RequestHeader(name = SESSION, required = false) String session,
            @RequestPart("cv") MultipartFile cv, HttpServletRequest http) {
        limiter.require("portal-cv:ip:" + http.getRemoteAddr(), 20, Duration.ofHours(1));
        UUID tenant = company(slug).id();
        // Vérifié avant d'ouvrir la transaction, et seulement pour une session valable.
        tenantScope.run(tenant, () -> portal.require(session));
        Uploads.Upload upload = uploads.check(cv, DocumentType.CV_TYPES);
        tenantScope.run(tenant, () -> portal.addCv(session, upload));
    }

    @GetMapping("/me/cv")
    ResponseEntity<byte[]> cv(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session) {
        DocumentContent document = inCompany(slug, () -> portal.cv(session));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(document.filename(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(document.content());
    }

    @GetMapping("/applications")
    List<CandidateApplication> applications(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session,
            @RequestParam(name = "locale", required = false) String locale) {
        CompanyView company = company(slug);
        String language = locale == null ? company.defaultLocale() : locale;
        return tenantScope.execute(company.id(), () -> portal.applications(session, language));
    }

    @PostMapping("/data-link")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void dataLink(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session,
            @Valid @RequestBody DataLinkRequest body, @RequestParam(name = "locale", required = false) String locale,
            HttpServletRequest http) {
        limiter.require("data-link:ip:" + http.getRemoteAddr(), 10, Duration.ofHours(1));
        CompanyView company = company(slug);
        String language = locale == null ? company.defaultLocale() : locale;
        tenantScope.run(company.id(), () -> portal.requestData(session, body.request(), language));
    }

    @PostMapping("/talent-pool/consent")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void joinTalentPool(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session,
            @RequestParam(name = "locale", required = false) String locale) {
        CompanyView company = company(slug);
        String language = locale == null ? company.defaultLocale() : locale;
        tenantScope.run(company.id(), () -> portal.joinTalentPool(session, language));
    }

    @PostMapping("/talent-pool/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void leaveTalentPool(@PathVariable("company") String slug,
            @RequestHeader(name = SESSION, required = false) String session) {
        run(slug, () -> portal.leaveTalentPool(session));
    }

    private CompanyView company(String slug) {
        return companies.findBySlug(slug)
                .orElseThrow(() -> ApiException.notFound("company.not_found", "Entreprise introuvable"));
    }

    private <T> T inCompany(String slug, Supplier<T> work) {
        return tenantScope.execute(company(slug).id(), work);
    }

    private void run(String slug, Runnable work) {
        tenantScope.run(company(slug).id(), work);
    }
}

package ma.talenthub.compliance.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.compliance.domain.DataLinks;
import ma.talenthub.compliance.domain.PrivacyService;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Le candidat exerce ses droits avec le lien reçu à son adresse (E2). */
@RestController
@Profile("api")
@Tag(name = "Site carrière")
class PublicDataController {

    /** @param done la personne est déjà effacée : plus rien à faire avec ce lien */
    record DataRequest(String companyName, String companySlug, String brandColor, String firstName,
            DataRights.Request request, Instant expiresAt, boolean done, String locale) {
    }

    private final DataLinks links;
    private final PrivacyService privacy;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final AuditTrail audit;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;

    PublicDataController(DataLinks links, PrivacyService privacy, Candidates candidates, CompanyDirectory companies,
            AuditTrail audit, TenantScope tenantScope, RateLimiter limiter) {
        this.links = links;
        this.privacy = privacy;
        this.candidates = candidates;
        this.companies = companies;
        this.audit = audit;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
    }

    @GetMapping("/api/v1/public/data/{token}")
    DataRequest view(@PathVariable String token) {
        DataLinks.Reference link = require(token);
        return tenantScope.execute(link.tenantId(), () -> {
            CompanyView company = companies.get(link.tenantId());
            CandidateView candidate = candidates.get(link.candidateId());
            return new DataRequest(company.name(), company.slug(), company.brandColor(),
                    candidate.anonymized() ? null : candidate.firstName(), link.request(), link.expiresAt(),
                    candidate.anonymized(), candidate.locale());
        });
    }

    @GetMapping("/api/v1/public/data/{token}/file")
    ResponseEntity<byte[]> download(@PathVariable String token, HttpServletRequest http) {
        DataLinks.Reference link = require(token, DataRights.Request.EXPORT);
        limiter.require("data-download:" + http.getRemoteAddr(), 10, Duration.ofHours(1));
        return PrivacyController.zip(tenantScope.execute(link.tenantId(), () -> {
            requireNotErased(link);
            PrivacyService.Export export = privacy.export(link.candidateId());
            audit.record("candidate.data_downloaded", "candidate", link.candidateId());
            return export;
        }));
    }

    @PostMapping("/api/v1/public/data/{token}/erasure")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void erase(@PathVariable String token) {
        DataLinks.Reference link = require(token, DataRights.Request.ERASURE);
        TenantContext.run(link.tenantId(), () -> privacy.erase(link.candidateId(), Erasure.REQUEST));
    }

    private void requireNotErased(DataLinks.Reference link) {
        if (candidates.get(link.candidateId()).anonymized()) {
            throw ApiException.conflict("candidate.anonymized", "Les données de ce candidat ont été effacées");
        }
    }

    private DataLinks.Reference require(String token) {
        return links.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
    }

    private DataLinks.Reference require(String token, DataRights.Request request) {
        DataLinks.Reference link = require(token);
        if (link.request() != request) {
            throw ApiException.notFound("link.expired", "Ce lien n'est plus valable");
        }
        return link;
    }
}

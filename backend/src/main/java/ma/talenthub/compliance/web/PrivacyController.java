package ma.talenthub.compliance.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.domain.PrivacyService;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Demandes de candidats traitées par l'entreprise, et durée de conservation (E2). */
@RestController
@Profile("api")
@Tag(name = "Données personnelles")
class PrivacyController {

    /** Annonce des effacements à venir : le mois qui vient. */
    private static final Duration NOTICE = Duration.of(30, ChronoUnit.DAYS);

    record Retention(int months, List<PrivacyService.Expiring> expiringSoon, long erased) {
    }

    record PurgeResult(int erased) {
    }

    private final PrivacyService privacy;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final AuditTrail audit;
    private final Clock clock;

    PrivacyController(PrivacyService privacy, Candidates candidates, CompanyDirectory companies, AuditTrail audit,
            Clock clock) {
        this.privacy = privacy;
        this.candidates = candidates;
        this.companies = companies;
        this.audit = audit;
        this.clock = clock;
    }

    @GetMapping("/api/v1/candidates/{candidateId}/export")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    ResponseEntity<byte[]> export(@PathVariable UUID candidateId) {
        PrivacyService.Export export = privacy.export(candidateId);
        audit.record("candidate.exported", "candidate", candidateId);
        return zip(export);
    }

    /** Suppression demandée par écrit au service recrutement, par exemple. Irréversible. */
    @DeleteMapping("/api/v1/candidates/{candidateId}/personal-data")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void erase(@PathVariable UUID candidateId) {
        privacy.erase(candidateId, Erasure.ADMIN);
    }

    @GetMapping("/api/v1/compliance/retention")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    Retention retention() {
        return new Retention(companies.get(TenantContext.require()).retentionMonths(),
                privacy.expiring(clock.instant().plus(NOTICE)), candidates.anonymizedCount());
    }

    /** Sans attendre la purge de la nuit. */
    @PostMapping("/api/v1/compliance/retention/run")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    PurgeResult run() {
        int erased = privacy.purge(clock.instant());
        audit.record("retention.run", "company", TenantContext.require(), Map.of("erased", erased));
        return new PurgeResult(erased);
    }

    static ResponseEntity<byte[]> zip(PrivacyService.Export export) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("application/zip"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(export.fileName(), StandardCharsets.UTF_8)
                        .build()
                        .toString())
                .body(export.content());
    }
}

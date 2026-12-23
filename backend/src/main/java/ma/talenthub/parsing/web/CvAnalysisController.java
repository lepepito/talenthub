package ma.talenthub.parsing.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Analyse du CV joint à une candidature, et ses corrections. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/applications/{applicationId}/cv-analysis")
class CvAnalysisController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record Language(@NotBlank @Pattern(regexp = "[a-z]{2,3}") String code, LanguageLevel level) {
    }

    record CorrectionRequest(@Min(0) @Max(600) Integer experienceMonths, EducationLevel educationLevel,
            @Size(max = 100) List<@NotBlank @Size(max = 60) String> skills,
            @Size(max = 20) List<@NotNull @Valid Language> languages, @Size(max = 80) String city) {
    }

    private final Applications applications;
    private final CvAnalyses analyses;
    private final AuditTrail audit;

    CvAnalysisController(Applications applications, CvAnalyses analyses, AuditTrail audit) {
        this.applications = applications;
        this.analyses = analyses;
        this.audit = audit;
    }

    @GetMapping
    CvAnalysisView get(@PathVariable UUID applicationId, CurrentUser current) {
        return analyses.find(document(applicationId, current))
                .orElseThrow(() -> ApiException.notFound("cv.analysis_not_found", "Ce CV n'a pas encore été analysé"));
    }

    @PutMapping
    @PreAuthorize(WRITE)
    @Transactional
    CvAnalysisView correct(@PathVariable UUID applicationId, @Valid @RequestBody CorrectionRequest request,
            CurrentUser current) {
        ApplicationRef application = applications.requireVisible(applicationId, current);
        List<CvProfile.LanguageSkill> languages = request.languages() == null ? null : request.languages().stream()
                .map(l -> new CvProfile.LanguageSkill(l.code(), l.level()))
                .toList();
        CvAnalysisView view = analyses.correct(document(application),
                new CvAnalyses.Correction(request.experienceMonths(), request.educationLevel(), request.skills(),
                        languages, request.city()));
        audit.record("candidate.cv_corrected", "candidate", application.candidateId(),
                Map.of("applicationId", applicationId.toString()));
        return view;
    }

    /** Relance, ou première analyse d'un CV déposé avant que l'analyse n'existe. */
    @PostMapping("/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(WRITE)
    void retry(@PathVariable UUID applicationId, CurrentUser current) {
        analyses.retry(document(applicationId, current));
    }

    private UUID document(UUID applicationId, CurrentUser current) {
        return document(applications.requireVisible(applicationId, current));
    }

    private static UUID document(ApplicationRef application) {
        if (application.documentId() == null) {
            throw ApiException.notFound("cv.missing", "Cette candidature n'a pas de CV");
        }
        return application.documentId();
    }
}

package ma.talenthub.assessments.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.CandidateLinks;
import ma.talenthub.assessments.domain.AssessmentLinks;
import ma.talenthub.assessments.domain.AssessmentViews.AnswersInput;
import ma.talenthub.assessments.domain.AssessmentViews.CandidateTest;
import ma.talenthub.assessments.domain.AssessmentViews.TakingView;
import ma.talenthub.assessments.domain.TakingService;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La passation d'un test avec son lien personnel, sans compte. */
@RestController
@Profile("api")
@Tag(name = "Site carrière")
class PublicAssessmentController {

    private final TakingService taking;
    private final AssessmentLinks links;
    private final CandidateLinks candidateLinks;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;

    PublicAssessmentController(TakingService taking, AssessmentLinks links, CandidateLinks candidateLinks,
            TenantScope tenantScope, RateLimiter limiter) {
        this.taking = taking;
        this.links = links;
        this.candidateLinks = candidateLinks;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
    }

    @GetMapping("/api/v1/public/tests/{token}")
    TakingView view(@PathVariable String token) {
        AssessmentLinks.Reference reference = require(token);
        return tenantScope.execute(reference.tenantId(), () -> taking.view(reference.sessionId()));
    }

    @PostMapping("/api/v1/public/tests/{token}/start")
    TakingView start(@PathVariable String token, HttpServletRequest http) {
        AssessmentLinks.Reference reference = require(token);
        limit(reference, http);
        return tenantScope.execute(reference.tenantId(), () -> taking.start(reference.sessionId()));
    }

    @PutMapping("/api/v1/public/tests/{token}/answers")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void save(@PathVariable String token, @Valid @RequestBody AnswersInput input, HttpServletRequest http) {
        AssessmentLinks.Reference reference = require(token);
        limit(reference, http);
        tenantScope.run(reference.tenantId(), () -> taking.save(reference.sessionId(), input.answers()));
    }

    @PostMapping("/api/v1/public/tests/{token}/submit")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submit(@PathVariable String token, @Valid @RequestBody AnswersInput input, HttpServletRequest http) {
        AssessmentLinks.Reference reference = require(token);
        limit(reference, http);
        tenantScope.run(reference.tenantId(), () -> taking.submit(reference.sessionId(), input.answers()));
    }

    /** Les tests à passer ou remis, affichés sur la page de suivi. */
    @GetMapping("/api/v1/public/tracking/{token}/assessments")
    List<CandidateTest> tracking(@PathVariable String token) {
        CandidateLinks.Link link = candidateLinks.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
        return tenantScope.execute(link.tenantId(),
                () -> taking.forCandidate(candidateLinks.resolve(link).id()));
    }

    /** Large : la page enregistre les réponses au fil de la saisie. */
    private void limit(AssessmentLinks.Reference reference, HttpServletRequest http) {
        limiter.require("test:" + reference.sessionId() + ":" + http.getRemoteAddr(), 1_200, Duration.ofHours(1));
    }

    private AssessmentLinks.Reference require(String token) {
        return links.read(token)
                .orElseThrow(() -> ApiException.notFound("assessment.link_invalid", "Lien invalide"));
    }
}

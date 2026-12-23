package ma.talenthub.matching.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.matching.domain.MatchingService;
import ma.talenthub.matching.domain.OfferRescoreJob;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Score expliqué d'une candidature. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
class ScoreController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    /** @param ratio nul pour revenir au jugement automatique */
    record CorrectionRequest(@NotBlank @Size(max = 80) String criterion, @DecimalMin("0") @DecimalMax("1") Double ratio,
            @Size(max = 500) String note) {
    }

    private final MatchingService matching;
    private final OfferCatalog offers;
    private final JobQueue jobs;

    ScoreController(MatchingService matching, OfferCatalog offers, JobQueue jobs) {
        this.matching = matching;
        this.offers = offers;
        this.jobs = jobs;
    }

    @GetMapping("/applications/{applicationId}/score")
    MatchingService.ScoreView get(@PathVariable UUID applicationId, CurrentUser current) {
        return matching.get(applicationId, current);
    }

    @PutMapping("/applications/{applicationId}/score")
    @PreAuthorize(WRITE)
    MatchingService.ScoreView correct(@PathVariable UUID applicationId, @Valid @RequestBody CorrectionRequest request,
            CurrentUser current) {
        return matching.correct(applicationId, request.criterion(), request.ratio(), request.note(), current);
    }

    /** Recalcule toute l'offre, et lit les CV qui ne l'ont pas encore été. */
    @PostMapping("/offers/{offerId}/score")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(WRITE)
    void rescore(@PathVariable UUID offerId) {
        jobs.enqueue(OfferRescoreJob.TYPE, Map.of("offerId", offers.get(offerId).id().toString()));
    }
}

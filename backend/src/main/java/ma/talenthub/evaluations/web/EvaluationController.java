package ma.talenthub.evaluations.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.evaluations.Recommendation;
import ma.talenthub.evaluations.domain.EvaluationService;
import ma.talenthub.evaluations.domain.EvaluationViews;
import ma.talenthub.evaluations.domain.ScorecardService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Grilles d'évaluation et avis. L'équipe règle les grilles ; chacun évalue pour son propre compte. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Évaluations")
class EvaluationController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record CriterionRequest(UUID id, @NotBlank @Size(max = 80) String label, @Min(1) @Max(5) int weight) {
    }

    record ScorecardRequest(@NotEmpty @Size(max = 10) List<@Valid @NotNull CriterionRequest> criteria) {
    }

    record RatingRequest(@NotNull UUID criterionId, @Min(1) @Max(4) Integer score, @Size(max = 500) String note) {
    }

    record SheetRequest(@NotNull @Size(max = 10) List<@Valid @NotNull RatingRequest> ratings,
            @Size(max = 4000) String comment, Recommendation recommendation) {

        EvaluationService.Input toInput() {
            return new EvaluationService.Input(ratings.stream()
                    .map(r -> new EvaluationService.RatingInput(r.criterionId(), r.score(), r.note()))
                    .toList(), comment, recommendation);
        }
    }

    record AskRequest(@NotEmpty @Size(max = 10) List<@NotNull UUID> userIds) {
    }

    private final EvaluationService evaluations;
    private final ScorecardService scorecards;

    EvaluationController(EvaluationService evaluations, ScorecardService scorecards) {
        this.evaluations = evaluations;
        this.scorecards = scorecards;
    }

    @GetMapping("/offers/{offerId}/stages/{stageId}/scorecard")
    ScorecardService.Grid scorecard(@PathVariable UUID offerId, @PathVariable UUID stageId, CurrentUser user) {
        return scorecards.get(offerId, stageId, user);
    }

    @PutMapping("/offers/{offerId}/stages/{stageId}/scorecard")
    @PreAuthorize(WRITE)
    ScorecardService.Grid saveScorecard(@PathVariable UUID offerId, @PathVariable UUID stageId,
            @Valid @RequestBody ScorecardRequest request, CurrentUser user) {
        return scorecards.save(offerId, stageId, request.criteria().stream()
                .map(c -> new ScorecardService.CriterionInput(c.id(), c.label(), c.weight()))
                .toList(), user);
    }

    @GetMapping("/applications/{applicationId}/evaluations")
    EvaluationViews.ApplicationEvaluations forApplication(@PathVariable UUID applicationId, CurrentUser user) {
        return evaluations.of(applicationId, user);
    }

    /** Enregistre mon brouillon. */
    @PutMapping("/applications/{applicationId}/evaluations/{stageId}")
    EvaluationViews.ApplicationEvaluations draft(@PathVariable UUID applicationId, @PathVariable UUID stageId,
            @Valid @RequestBody SheetRequest request, CurrentUser user) {
        evaluations.save(applicationId, stageId, request.toInput(), false, user);
        return evaluations.of(applicationId, user);
    }

    /** Envoie mon évaluation : elle ne change plus, et je vois celles des autres. */
    @PostMapping("/applications/{applicationId}/evaluations/{stageId}/submit")
    EvaluationViews.ApplicationEvaluations submit(@PathVariable UUID applicationId, @PathVariable UUID stageId,
            @Valid @RequestBody SheetRequest request, CurrentUser user) {
        evaluations.save(applicationId, stageId, request.toInput(), true, user);
        return evaluations.of(applicationId, user);
    }

    /** Voir les avis sans donner le sien, qui n'est alors plus possible à cette étape. */
    @PostMapping("/applications/{applicationId}/evaluations/{stageId}/reveal")
    EvaluationViews.ApplicationEvaluations reveal(@PathVariable UUID applicationId, @PathVariable UUID stageId,
            CurrentUser user) {
        evaluations.reveal(applicationId, stageId, user);
        return evaluations.of(applicationId, user);
    }

    @PostMapping("/applications/{applicationId}/evaluations/{stageId}/requests")
    @PreAuthorize(WRITE)
    EvaluationViews.ApplicationEvaluations ask(@PathVariable UUID applicationId, @PathVariable UUID stageId,
            @Valid @RequestBody AskRequest request, CurrentUser user) {
        evaluations.request(applicationId, stageId, request.userIds(), user);
        return evaluations.of(applicationId, user);
    }

    @GetMapping("/evaluations/pending")
    List<EvaluationViews.Pending> pending(CurrentUser user) {
        return evaluations.pending(user);
    }
}

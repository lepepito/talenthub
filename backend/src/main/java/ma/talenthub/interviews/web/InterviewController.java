package ma.talenthub.interviews.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ma.talenthub.interviews.domain.InterviewService;
import ma.talenthub.interviews.domain.InterviewViews;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Entretiens côté équipe de recrutement. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Entretiens")
class InterviewController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record SlotsRequest(List<Instant> slots, String note) {
    }

    record CancelRequest(boolean notifyCandidate) {
    }

    record AcceptRequest(@NotNull UUID userId) {
    }

    private final InterviewService interviews;

    InterviewController(InterviewService interviews) {
        this.interviews = interviews;
    }

    @GetMapping("/applications/{applicationId}/interviews")
    List<InterviewViews.Item> forApplication(@PathVariable UUID applicationId, CurrentUser user) {
        return interviews.forApplication(applicationId, user);
    }

    /** Créneaux libres d'après les agendas des intervenants choisis. */
    @PostMapping("/applications/{applicationId}/interviews/suggestions")
    @PreAuthorize(WRITE)
    InterviewService.Suggestions suggest(@PathVariable UUID applicationId,
            @RequestBody InterviewService.SuggestRequest request, CurrentUser user) {
        return interviews.suggest(applicationId, request, user);
    }

    @PostMapping("/applications/{applicationId}/interviews")
    @PreAuthorize(WRITE)
    @ResponseStatus(HttpStatus.CREATED)
    InterviewViews.Item schedule(@PathVariable UUID applicationId,
            @RequestBody InterviewService.ScheduleRequest request, CurrentUser user) {
        return interviews.schedule(applicationId, request, user);
    }

    @GetMapping("/interviews")
    List<InterviewViews.Item> pending(CurrentUser user) {
        return interviews.pending(user);
    }

    @GetMapping("/interviews/{id}")
    InterviewViews.Item view(@PathVariable UUID id, CurrentUser user) {
        return interviews.view(id, user);
    }

    @PostMapping("/interviews/{id}/slots")
    @PreAuthorize(WRITE)
    InterviewViews.Item proposeAgain(@PathVariable UUID id, @RequestBody SlotsRequest request, CurrentUser user) {
        return interviews.proposeAgain(id, request.slots(), request.note(), user);
    }

    @PostMapping("/interviews/{id}/slots/{slotId}/confirm")
    @PreAuthorize(WRITE)
    InterviewViews.Item confirm(@PathVariable UUID id, @PathVariable UUID slotId, CurrentUser user) {
        return interviews.confirm(id, slotId, user);
    }

    @PostMapping("/interviews/{id}/cancel")
    @PreAuthorize(WRITE)
    InterviewViews.Item cancel(@PathVariable UUID id, @RequestBody CancelRequest request, CurrentUser user) {
        return interviews.cancel(id, request.notifyCandidate(), user);
    }

    @PostMapping("/interviews/{id}/accept-change")
    @PreAuthorize(WRITE)
    InterviewViews.Item acceptChange(@PathVariable UUID id, @RequestBody AcceptRequest request, CurrentUser user) {
        return interviews.acceptChange(id, request.userId(), user);
    }

    @PostMapping("/interviews/{id}/keep")
    @PreAuthorize(WRITE)
    InterviewViews.Item keep(@PathVariable UUID id, CurrentUser user) {
        return interviews.keep(id, user);
    }

    @PostMapping("/interviews/{id}/sync")
    @PreAuthorize(WRITE)
    InterviewViews.Item sync(@PathVariable UUID id, CurrentUser user) {
        return interviews.synchronise(id, user);
    }
}

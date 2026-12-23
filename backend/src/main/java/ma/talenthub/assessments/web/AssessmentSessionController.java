package ma.talenthub.assessments.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import ma.talenthub.assessments.domain.AssessmentViews.GradingInput;
import ma.talenthub.assessments.domain.AssessmentViews.SendInput;
import ma.talenthub.assessments.domain.AssessmentViews.SessionSummary;
import ma.talenthub.assessments.domain.AssessmentViews.SessionView;
import ma.talenthub.assessments.domain.AssessmentViews.ToGrade;
import ma.talenthub.assessments.domain.SessionService;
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

/** Les tests envoyés aux candidats et leur correction. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Tests en ligne")
class AssessmentSessionController {

    private final SessionService sessions;

    AssessmentSessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    @GetMapping("/applications/{applicationId}/assessments")
    List<SessionSummary> list(@PathVariable UUID applicationId, CurrentUser current) {
        return sessions.list(applicationId, current);
    }

    @PostMapping("/applications/{applicationId}/assessments")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    @ResponseStatus(HttpStatus.CREATED)
    SessionSummary send(@PathVariable UUID applicationId, @Valid @RequestBody SendInput input, CurrentUser current) {
        return sessions.send(applicationId, input, current);
    }

    @GetMapping("/assessment-sessions/to-grade")
    List<ToGrade> toGrade(CurrentUser current) {
        return sessions.toGrade(current);
    }

    @GetMapping("/assessment-sessions/{id}")
    SessionView view(@PathVariable UUID id, CurrentUser current) {
        return sessions.view(id, current);
    }

    @PutMapping("/assessment-sessions/{id}/grades")
    SessionView grade(@PathVariable UUID id, @Valid @RequestBody GradingInput input, CurrentUser current) {
        return sessions.grade(id, input, current);
    }

    @PostMapping("/assessment-sessions/{id}/cancel")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@PathVariable UUID id, CurrentUser current) {
        sessions.cancel(id, current);
    }
}

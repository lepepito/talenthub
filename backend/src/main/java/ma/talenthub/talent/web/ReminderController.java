package ma.talenthub.talent.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.talent.domain.ReminderService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
class ReminderController {

    record ReminderRequest(UUID applicationId, UUID assigneeId, @NotNull LocalDate dueOn,
            @NotBlank @Size(max = 500) String note) {
    }

    private final ReminderService reminders;

    ReminderController(ReminderService reminders) {
        this.reminders = reminders;
    }

    @GetMapping("/reminders")
    List<ReminderService.ReminderView> open(@RequestParam(defaultValue = "true") boolean mine, CurrentUser current) {
        return reminders.open(mine, current);
    }

    @GetMapping("/candidates/{candidateId}/reminders")
    List<ReminderService.ReminderView> of(@PathVariable UUID candidateId) {
        return reminders.of(candidateId);
    }

    @PostMapping("/candidates/{candidateId}/reminders")
    @ResponseStatus(HttpStatus.CREATED)
    ReminderService.ReminderView create(@PathVariable UUID candidateId, @Valid @RequestBody ReminderRequest request,
            CurrentUser current) {
        return reminders.create(candidateId, request.applicationId(), request.assigneeId(), request.dueOn(),
                request.note(), current);
    }

    @PostMapping("/reminders/{reminderId}/done")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void done(@PathVariable UUID reminderId, CurrentUser current) {
        reminders.done(reminderId, current);
    }

    @DeleteMapping("/reminders/{reminderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID reminderId) {
        reminders.delete(reminderId);
    }
}

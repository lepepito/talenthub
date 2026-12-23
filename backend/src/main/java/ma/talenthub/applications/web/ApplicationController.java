package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.Availability;
import ma.talenthub.applications.RejectionReason;
import ma.talenthub.applications.domain.ApplicationService;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Candidatures")
class ApplicationController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record MoveRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> ids, @NotNull UUID stageId) {
    }

    record RejectRequest(@NotEmpty @Size(max = 500) List<@NotNull UUID> ids, @NotNull RejectionReason reason,
            @Size(max = 2000) String comment, boolean sendEmail) {
    }

    record MessageRequest(@Size(max = 80) String templateKey, @Size(max = 200) String subject,
            @Size(max = 10000) String body) {
    }

    record ManualRequest(
            @NotBlank @Size(max = 80) String firstName,
            @NotBlank @Size(max = 80) String lastName,
            @Email @Size(max = 254) String email,
            @Size(max = 40) @Pattern(regexp = "[0-9+ ().-]*") String phone,
            @Size(max = 80) String city,
            @NotNull ApplicationSource source,
            @Size(max = 120) String sourceDetail,
            @Pattern(regexp = "fr|ar|en") String locale,
            boolean sendEmail,
            @Min(0) @Max(10_000_000) Integer expectedSalary,
            Availability availability) {

        ManualRequest {
            // Champ laissé vide : pas d'adresse, plutôt qu'une adresse invalide.
            email = email == null || email.isBlank() ? null : email.strip();
        }
    }

    record Created(UUID id) {
    }

    record Link(String url) {
    }

    private final ApplicationService applications;
    private final Uploads uploads;

    ApplicationController(ApplicationService applications, Uploads uploads) {
        this.applications = applications;
        this.uploads = uploads;
    }

    @GetMapping("/offers/{offerId}/applications")
    ApplicationService.Board board(@PathVariable UUID offerId, CurrentUser current) {
        return applications.board(offerId, current);
    }

    @PostMapping(path = "/offers/{offerId}/applications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(WRITE)
    Created add(@PathVariable UUID offerId, @Valid @RequestPart("application") ManualRequest request,
            @RequestPart(name = "cv", required = false) MultipartFile cv, CurrentUser current) {
        Uploads.Upload upload = cv == null || cv.isEmpty() ? null : uploads.check(cv, DocumentType.CV_TYPES);
        var contact = new CandidateContact(request.firstName(), request.lastName(), request.email(), request.phone(),
                request.city(), request.locale());
        return new Created(applications.addManually(offerId, new ApplicationService.ManualApplication(contact,
                request.source(), request.sourceDetail(), request.sendEmail(), request.expectedSalary(),
                request.availability()), upload, current));
    }

    @GetMapping("/applications/counts")
    List<ApplicationService.OfferCounts> counts(@RequestParam @Size(max = 100) List<UUID> offerIds,
            CurrentUser current) {
        return applications.counts(offerIds, current);
    }

    @GetMapping("/applications/{id}")
    ApplicationService.Detail detail(@PathVariable UUID id, CurrentUser current) {
        return applications.detail(id, current);
    }

    @PostMapping("/applications/move")
    @PreAuthorize(WRITE)
    ApplicationService.ActionResult move(@Valid @RequestBody MoveRequest request, CurrentUser current) {
        return applications.move(request.ids(), request.stageId(), current);
    }

    @PostMapping("/applications/reject")
    @PreAuthorize(WRITE)
    ApplicationService.ActionResult reject(@Valid @RequestBody RejectRequest request, CurrentUser current) {
        return applications.reject(request.ids(), request.reason(), request.comment(), request.sendEmail(), current);
    }

    @PostMapping("/applications/{id}/reopen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void reopen(@PathVariable UUID id, CurrentUser current) {
        applications.reopen(id, current);
    }

    @PostMapping("/applications/{id}/keep")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void keep(@PathVariable UUID id, CurrentUser current) {
        applications.keep(id, current);
    }

    /** Les messages du candidat ont été lus : ils ne sont plus signalés. */
    @PostMapping("/applications/{id}/messages/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void markMessagesRead(@PathVariable UUID id, CurrentUser current) {
        applications.markMessagesRead(id, current);
    }

    @PostMapping("/applications/{id}/messages")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize(WRITE)
    void message(@PathVariable UUID id, @Valid @RequestBody MessageRequest request, CurrentUser current) {
        applications.sendMessage(id, request.templateKey(), request.subject(), request.body(), current);
    }

    @GetMapping("/applications/{id}/documents/{documentId}/link")
    Link documentLink(@PathVariable UUID id, @PathVariable UUID documentId, CurrentUser current) {
        return new Link("/api/v1/public/files/" + applications.documentToken(id, documentId, current));
    }
}

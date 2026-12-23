package ma.talenthub.collaboration.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.collaboration.domain.NoteService;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Notes d'équipe. Le responsable du recrutement écrit aussi, sur les candidatures de ses offres. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER', 'HIRING_MANAGER')")
class NoteController {

    record NoteRequest(@Size(max = 5000) String body) {
    }

    record Link(String url) {
    }

    private final NoteService notes;
    private final Uploads uploads;

    NoteController(NoteService notes, Uploads uploads) {
        this.notes = notes;
        this.uploads = uploads;
    }

    @GetMapping("/applications/{applicationId}/notes")
    NoteService.Notes list(@PathVariable UUID applicationId, CurrentUser current) {
        return notes.list(applicationId, current);
    }

    @PostMapping(path = "/applications/{applicationId}/notes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    NoteService.NoteView add(@PathVariable UUID applicationId, @Valid @RequestPart("note") NoteRequest request,
            @RequestPart(name = "files", required = false) List<MultipartFile> files, CurrentUser current) {
        List<Uploads.Upload> checked = files == null ? List.of() : files.stream()
                .filter(f -> !f.isEmpty())
                .map(f -> uploads.check(f, DocumentType.CV_TYPES))
                .toList();
        return notes.add(applicationId, request.body(), checked, current);
    }

    @PostMapping("/applications/{applicationId}/notes/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@PathVariable UUID applicationId, CurrentUser current) {
        notes.markRead(applicationId, current);
    }

    @DeleteMapping("/notes/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID noteId, CurrentUser current) {
        notes.delete(noteId, current);
    }

    @GetMapping("/notes/attachments/{attachmentId}/link")
    Link link(@PathVariable UUID attachmentId, CurrentUser current) {
        return new Link("/api/v1/public/attachments/" + notes.downloadToken(attachmentId, current));
    }

    @GetMapping("/mentions")
    List<NoteService.MentionView> mentions(CurrentUser current) {
        return notes.mentionsOf(current);
    }
}

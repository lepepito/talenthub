package ma.talenthub.hiring.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import ma.talenthub.hiring.domain.DecisionService;
import ma.talenthub.hiring.domain.Hiring.ConclusionInput;
import ma.talenthub.hiring.domain.Hiring.DecisionView;
import ma.talenthub.hiring.domain.Hiring.LetterInput;
import ma.talenthub.hiring.domain.Hiring.LetterTerms;
import ma.talenthub.hiring.domain.Hiring.LetterView;
import ma.talenthub.hiring.domain.Hiring.OpenInput;
import ma.talenthub.hiring.domain.Hiring.PendingVote;
import ma.talenthub.hiring.domain.Hiring.TemplateInput;
import ma.talenthub.hiring.domain.Hiring.TemplateView;
import ma.talenthub.hiring.domain.Hiring.Text;
import ma.talenthub.hiring.domain.Hiring.VoteInput;
import ma.talenthub.hiring.domain.LetterService;
import ma.talenthub.hiring.domain.LetterTemplateService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Décision collégiale et lettre d'offre (D6). */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER', 'HIRING_MANAGER')")
@Tag(name = "Embauche")
class HiringController {

    private static final String WRITERS = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    private final DecisionService decisions;
    private final LetterService letters;
    private final LetterTemplateService templates;

    HiringController(DecisionService decisions, LetterService letters, LetterTemplateService templates) {
        this.decisions = decisions;
        this.letters = letters;
        this.templates = templates;
    }

    @GetMapping("/applications/{applicationId}/decision")
    ResponseEntity<DecisionView> decision(@PathVariable UUID applicationId, CurrentUser current) {
        return decisions.latest(applicationId, current)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PostMapping("/applications/{applicationId}/decision")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.CREATED)
    DecisionView open(@PathVariable UUID applicationId, @Valid @RequestBody OpenInput input, CurrentUser current) {
        return decisions.open(applicationId, input, current);
    }

    @PutMapping("/decisions/{id}/vote")
    DecisionView vote(@PathVariable UUID id, @Valid @RequestBody VoteInput input, CurrentUser current) {
        return decisions.vote(id, input, current);
    }

    @PostMapping("/decisions/{id}/conclude")
    DecisionView conclude(@PathVariable UUID id, @Valid @RequestBody ConclusionInput input, CurrentUser current) {
        return decisions.conclude(id, input, current);
    }

    @DeleteMapping("/decisions/{id}")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@PathVariable UUID id, CurrentUser current) {
        decisions.cancel(id, current);
    }

    @GetMapping("/decisions/pending")
    List<PendingVote> pending(CurrentUser current) {
        return decisions.waitingFor(current);
    }

    @GetMapping("/letter-templates")
    @PreAuthorize(WRITERS)
    List<TemplateView> templates() {
        return templates.list();
    }

    @PostMapping("/letter-templates")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.CREATED)
    TemplateView createTemplate(@Valid @RequestBody TemplateInput input) {
        return templates.create(input);
    }

    @PutMapping("/letter-templates/{id}")
    @PreAuthorize(WRITERS)
    TemplateView updateTemplate(@PathVariable UUID id, @Valid @RequestBody TemplateInput input) {
        return templates.update(id, input);
    }

    @DeleteMapping("/letter-templates/{id}")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteTemplate(@PathVariable UUID id) {
        templates.delete(id);
    }

    @GetMapping("/applications/{applicationId}/letters")
    List<LetterView> letters(@PathVariable UUID applicationId, CurrentUser current) {
        return letters.list(applicationId, current);
    }

    @PostMapping("/applications/{applicationId}/letters/preview")
    @PreAuthorize(WRITERS)
    Text preview(@PathVariable UUID applicationId, @Valid @RequestBody LetterTerms terms, CurrentUser current) {
        return new Text(letters.preview(applicationId, terms, current));
    }

    @PostMapping("/applications/{applicationId}/letters")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.CREATED)
    LetterView createLetter(@PathVariable UUID applicationId, @Valid @RequestBody LetterInput input,
            CurrentUser current) {
        return letters.create(applicationId, input, current);
    }

    @PutMapping("/letters/{id}")
    @PreAuthorize(WRITERS)
    LetterView updateLetter(@PathVariable UUID id, @Valid @RequestBody LetterInput input, CurrentUser current) {
        return letters.update(id, input, current);
    }

    @GetMapping("/letters/{id}/pdf")
    ResponseEntity<byte[]> pdf(@PathVariable UUID id, CurrentUser current) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("lettre-d-offre.pdf").build().toString())
                .body(letters.document(id, current));
    }

    @PostMapping("/letters/{id}/send")
    @PreAuthorize(WRITERS)
    LetterView send(@PathVariable UUID id, CurrentUser current) {
        return letters.send(id, current);
    }

    @PostMapping("/letters/{id}/cancel")
    @PreAuthorize(WRITERS)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelLetter(@PathVariable UUID id, CurrentUser current) {
        letters.cancel(id, current);
    }
}

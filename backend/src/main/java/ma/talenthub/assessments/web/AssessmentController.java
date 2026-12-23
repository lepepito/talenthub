package ma.talenthub.assessments.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import ma.talenthub.assessments.domain.AssessmentLibrary;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentInput;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentSummary;
import ma.talenthub.assessments.domain.AssessmentViews.AssessmentView;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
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

/** La bibliothèque de tests de l'entreprise (D5). */
@RestController
@Profile("api")
@RequestMapping("/api/v1/assessments")
@Tag(name = "Tests en ligne")
class AssessmentController {

    private final AssessmentLibrary library;

    AssessmentController(AssessmentLibrary library) {
        this.library = library;
    }

    @GetMapping
    List<AssessmentSummary> list() {
        return library.list();
    }

    @GetMapping("/{id}")
    AssessmentView get(@PathVariable UUID id) {
        return library.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    @ResponseStatus(HttpStatus.CREATED)
    AssessmentView create(@Valid @RequestBody AssessmentInput input) {
        return library.create(input);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    AssessmentView update(@PathVariable UUID id, @Valid @RequestBody AssessmentInput input) {
        return library.update(id, input);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void archive(@PathVariable UUID id) {
        library.archive(id);
    }
}

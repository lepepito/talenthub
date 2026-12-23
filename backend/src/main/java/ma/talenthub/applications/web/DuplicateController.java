package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.domain.DuplicateService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Doublons d'un candidat. Réservé aux recruteurs : on y voit des profils d'autres offres. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/applications/{applicationId}/duplicates")
@Tag(name = "Candidatures")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
class DuplicateController {

    record Merged(UUID applicationId) {
    }

    private final DuplicateService duplicates;

    DuplicateController(DuplicateService duplicates) {
        this.duplicates = duplicates;
    }

    @GetMapping
    List<DuplicateService.Profile> list(@PathVariable UUID applicationId) {
        return duplicates.of(applicationId);
    }

    @PostMapping("/{candidateId}/merge")
    Merged merge(@PathVariable UUID applicationId, @PathVariable UUID candidateId, CurrentUser current) {
        return new Merged(duplicates.merge(applicationId, candidateId, current));
    }

    @PostMapping("/{candidateId}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(@PathVariable UUID applicationId, @PathVariable UUID candidateId, CurrentUser current) {
        duplicates.dismiss(applicationId, candidateId, current);
    }
}

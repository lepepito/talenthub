package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.domain.MergeHistory;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Fusions de la fiche d'un candidat, et leur annulation. Mêmes droits que la fusion. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/applications/{applicationId}/merges")
@Tag(name = "Candidatures")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
class MergeController {

    record Undo(boolean differentPeople) {
    }

    private final MergeHistory history;

    MergeController(MergeHistory history) {
        this.history = history;
    }

    @GetMapping
    List<MergeHistory.Merge> list(@PathVariable UUID applicationId) {
        return history.of(applicationId);
    }

    @PostMapping("/{mergeId}/undo")
    MergeHistory.Undone undo(@PathVariable UUID applicationId, @PathVariable UUID mergeId,
            @RequestBody Undo request, CurrentUser current) {
        return history.undo(applicationId, mergeId, request.differentPeople(), current);
    }
}

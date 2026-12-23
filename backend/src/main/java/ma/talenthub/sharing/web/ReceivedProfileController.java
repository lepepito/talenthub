package ma.talenthub.sharing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.FileResponses;
import ma.talenthub.sharing.domain.ReceivedProfileService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Chez le client : les profils reçus d'un cabinet. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/sharing/received")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
@Tag(name = "Cabinet")
class ReceivedProfileController {

    record AddRequest(@NotNull UUID offerId) {
    }

    record Added(UUID applicationId) {
    }

    private final ReceivedProfileService profiles;

    ReceivedProfileController(ReceivedProfileService profiles) {
        this.profiles = profiles;
    }

    @GetMapping
    List<ReceivedProfileService.View> list() {
        return profiles.list();
    }

    @GetMapping("/{id}/cv")
    ResponseEntity<byte[]> cv(@PathVariable UUID id) {
        DocumentContent document = profiles.cv(id);
        return FileResponses.of(document.filename(), document.contentType(), document.content());
    }

    @PostMapping("/{id}/add")
    @ResponseStatus(HttpStatus.CREATED)
    Added add(@PathVariable UUID id, @Valid @RequestBody AddRequest request, CurrentUser current) {
        return new Added(profiles.add(id, request.offerId(), current));
    }

    @PostMapping("/{id}/dismiss")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void dismiss(@PathVariable UUID id) {
        profiles.dismiss(id);
    }
}

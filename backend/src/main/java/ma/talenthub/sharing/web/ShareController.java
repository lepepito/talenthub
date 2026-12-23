package ma.talenthub.sharing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.sharing.domain.ShareService;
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

/** Chez le cabinet : proposer un candidat à un client. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
@Tag(name = "Cabinet")
class ShareController {

    record ShareRequest(@NotNull UUID partnershipId, UUID documentId, @Size(max = 2000) String presentation) {
    }

    private final ShareService shares;

    ShareController(ShareService shares) {
        this.shares = shares;
    }

    @GetMapping("/applications/{applicationId}/shares")
    List<ShareService.ShareView> list(@PathVariable UUID applicationId, CurrentUser current) {
        return shares.forApplication(applicationId, current);
    }

    @PostMapping("/applications/{applicationId}/shares")
    @ResponseStatus(HttpStatus.CREATED)
    ShareService.ShareView request(@PathVariable UUID applicationId, @Valid @RequestBody ShareRequest request,
            CurrentUser current) {
        return shares.request(applicationId, request.partnershipId(), request.documentId(), request.presentation(),
                current);
    }

    @PostMapping("/sharing/shares/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancel(@PathVariable UUID id) {
        shares.cancel(id);
    }
}

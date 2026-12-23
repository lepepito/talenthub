package ma.talenthub.sharing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.sharing.domain.PartnershipService;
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

/** Liens entre un cabinet et ses clients. Seul un administrateur du client accepte une invitation. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
@Tag(name = "Cabinet")
class PartnershipController {

    private static final String ADMIN = "hasRole('COMPANY_ADMIN')";

    record InvitationRequest(@NotBlank @Size(max = 300) String address) {
    }

    private final PartnershipService partnerships;

    PartnershipController(PartnershipService partnerships) {
        this.partnerships = partnerships;
    }

    @GetMapping("/sharing/summary")
    PartnershipService.Summary summary() {
        return partnerships.summary();
    }

    @GetMapping("/sharing/partnerships")
    List<PartnershipService.View> list() {
        return partnerships.list();
    }

    @PostMapping("/clients/{clientId}/invitation")
    @ResponseStatus(HttpStatus.CREATED)
    PartnershipService.View invite(@PathVariable UUID clientId, @Valid @RequestBody InvitationRequest request,
            CurrentUser current) {
        return partnerships.invite(clientId, request.address(), current);
    }

    @PostMapping("/sharing/partnerships/{id}/accept")
    @PreAuthorize(ADMIN)
    PartnershipService.View accept(@PathVariable UUID id) {
        return partnerships.accept(id);
    }

    @PostMapping("/sharing/partnerships/{id}/decline")
    @PreAuthorize(ADMIN)
    PartnershipService.View decline(@PathVariable UUID id) {
        return partnerships.decline(id);
    }

    @PostMapping("/sharing/partnerships/{id}/end")
    @PreAuthorize(ADMIN)
    PartnershipService.View end(@PathVariable UUID id) {
        return partnerships.end(id);
    }
}

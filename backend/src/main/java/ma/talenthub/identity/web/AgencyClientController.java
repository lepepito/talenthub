package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.identity.domain.AgencyClientService;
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

/** Clients d'un cabinet de recrutement. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/clients")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER', 'HIRING_MANAGER')")
@Tag(name = "Cabinet")
class AgencyClientController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    record ClientRequest(@NotBlank @Size(max = 120) String name) {
    }

    private final AgencyClientService clients;

    AgencyClientController(AgencyClientService clients) {
        this.clients = clients;
    }

    @GetMapping
    List<AgencyClientService.ClientView> list() {
        return clients.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(WRITE)
    AgencyClientService.ClientView create(@Valid @RequestBody ClientRequest request) {
        return clients.create(request.name());
    }

    @PutMapping("/{id}")
    @PreAuthorize(WRITE)
    AgencyClientService.ClientView rename(@PathVariable UUID id, @Valid @RequestBody ClientRequest request) {
        return clients.rename(id, request.name());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void delete(@PathVariable UUID id) {
        clients.delete(id);
    }
}

package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import ma.talenthub.identity.domain.SupportService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1/platform")
@Tag(name = "Console de l'éditeur")
class SupportController {

    record SupportRequest(@NotBlank @Size(min = 10, max = 500) String reason) {
    }

    private final SupportService support;

    SupportController(SupportService support) {
        this.support = support;
    }

    @PostMapping("/companies/{companyId}/support-session")
    @PreAuthorize("hasRole('SERVICE_ADMIN')")
    SupportService.SupportSession open(@PathVariable UUID companyId, @Valid @RequestBody SupportRequest request,
            CurrentUser current) {
        return support.open(companyId, request.reason().strip(), current);
    }
}

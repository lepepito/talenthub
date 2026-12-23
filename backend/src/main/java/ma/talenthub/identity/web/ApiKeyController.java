package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.identity.domain.ApiKeyService;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestion des clés des partenaires, réservée aux administrateurs. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/api-keys")
@PreAuthorize("hasRole('COMPANY_ADMIN')")
@Tag(name = "Intégrations")
class ApiKeyController {

    record CreateRequest(@NotBlank @Size(max = 60) String name,
            @NotNull @Pattern(regexp = "JOB_BOARD|SOCIAL_NETWORK|REFERRAL|AGENCY") String channel) {
    }

    private final ApiKeyService keys;

    ApiKeyController(ApiKeyService keys) {
        this.keys = keys;
    }

    @GetMapping
    List<ApiKeyService.KeyView> list() {
        return keys.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ApiKeyService.CreatedKey create(@Valid @RequestBody CreateRequest request, CurrentUser current) {
        return keys.create(request.name(), request.channel(), current);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable UUID id) {
        keys.revoke(id);
    }
}

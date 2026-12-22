package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.identity.UserView;
import ma.talenthub.identity.domain.UserService;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1/users")
@Tag(name = "Équipe")
class UserController {

    record CreateUserRequest(@NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 120) String fullName, @NotNull Role role,
            @NotBlank @Size(min = 10, max = 72) String password, @Pattern(regexp = "fr|ar|en") String locale) {
    }

    record UpdateUserRequest(Role role, Boolean active) {
    }

    private final UserService users;

    UserController(UserService users) {
        this.users = users;
    }

    @GetMapping
    List<UserView> list() {
        return users.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    UserView create(@Valid @RequestBody CreateUserRequest request) {
        return users.create(new UserService.CreateUser(request.email(), request.fullName(), request.role(),
                request.password(), request.locale() == null ? "fr" : request.locale()));
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    UserView update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request, CurrentUser current) {
        return users.update(id, new UserService.UpdateUser(request.role(), request.active()), current);
    }
}

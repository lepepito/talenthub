package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Mon compte")
class AccountController {

    record Me(UserView user, CompanyView company) {
    }

    private final UserDirectory users;
    private final CompanyDirectory companies;

    AccountController(UserDirectory users, CompanyDirectory companies) {
        this.users = users;
        this.companies = companies;
    }

    @GetMapping("/me")
    Me me(CurrentUser current) {
        UserView user = users.byIds(java.util.List.of(current.userId())).get(current.userId());
        if (user == null || !user.active()) {
            throw ApiException.unauthorized("auth.account_disabled", "Ce compte n'est plus actif");
        }
        return new Me(user, companies.get(current.tenantId()));
    }
}

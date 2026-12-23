package ma.talenthub.sharing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import java.util.function.Consumer;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import ma.talenthub.shared.web.FileResponses;
import ma.talenthub.sharing.domain.ShareLinks;
import ma.talenthub.sharing.domain.ShareService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Le candidat répond avec le lien reçu à son adresse. */
@RestController
@Profile("api")
@Tag(name = "Site carrière")
class PublicShareController {

    private final ShareService shares;
    private final ShareLinks links;
    private final TenantScope tenantScope;

    PublicShareController(ShareService shares, ShareLinks links, TenantScope tenantScope) {
        this.shares = shares;
        this.links = links;
        this.tenantScope = tenantScope;
    }

    @GetMapping("/api/v1/public/shares/{token}")
    ShareService.Offer view(@PathVariable String token) {
        ShareLinks.Reference link = require(token);
        return tenantScope.execute(link.tenantId(), () -> shares.offer(link.shareId()));
    }

    @GetMapping("/api/v1/public/shares/{token}/cv")
    ResponseEntity<byte[]> cv(@PathVariable String token) {
        ShareLinks.Reference link = require(token);
        DocumentContent document = tenantScope.execute(link.tenantId(), () -> shares.cv(link.shareId()));
        return FileResponses.of(document.filename(), document.contentType(), document.content());
    }

    @PostMapping("/api/v1/public/shares/{token}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void accept(@PathVariable String token, @RequestParam(defaultValue = "fr") String locale) {
        String language = locale.matches("fr|ar|en") ? locale : "fr";
        act(token, id -> shares.accept(id, language));
    }

    @PostMapping("/api/v1/public/shares/{token}/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@PathVariable String token) {
        act(token, shares::decline);
    }

    @PostMapping("/api/v1/public/shares/{token}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@PathVariable String token) {
        act(token, shares::withdraw);
    }

    private void act(String token, Consumer<UUID> action) {
        ShareLinks.Reference link = require(token);
        tenantScope.run(link.tenantId(), () -> action.accept(link.shareId()));
    }

    private ShareLinks.Reference require(String token) {
        return links.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
    }
}

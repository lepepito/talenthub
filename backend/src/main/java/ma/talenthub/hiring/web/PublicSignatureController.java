package ma.talenthub.hiring.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import ma.talenthub.hiring.domain.Hiring.DeclineInput;
import ma.talenthub.hiring.domain.Hiring.SignInput;
import ma.talenthub.hiring.domain.Hiring.SigningView;
import ma.talenthub.hiring.domain.SignatureLinks;
import ma.talenthub.hiring.domain.SigningService;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** La lettre d'offre du candidat, avec son lien personnel et sans compte. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/public/signatures/{token}")
@Tag(name = "Site carrière")
class PublicSignatureController {

    private final SigningService signing;
    private final SignatureLinks links;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;

    PublicSignatureController(SigningService signing, SignatureLinks links, TenantScope tenantScope,
            RateLimiter limiter) {
        this.signing = signing;
        this.links = links;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
    }

    @GetMapping
    SigningView view(@PathVariable String token) {
        SignatureLinks.Reference reference = require(token);
        return tenantScope.execute(reference.tenantId(), () -> signing.view(reference.letterId()));
    }

    @GetMapping("/document")
    ResponseEntity<byte[]> document(@PathVariable String token) {
        SignatureLinks.Reference reference = require(token);
        SigningService.Document document =
                tenantScope.execute(reference.tenantId(), () -> signing.document(reference.letterId()));
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(document.filename()).build().toString())
                .body(document.content());
    }

    @PostMapping("/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void code(@PathVariable String token, HttpServletRequest http) {
        SignatureLinks.Reference reference = require(token);
        limiter.require("signature-code:ip:" + http.getRemoteAddr(), 10, Duration.ofHours(1));
        limiter.require("signature-code:letter:" + reference.letterId(), 3, Duration.ofMinutes(15));
        tenantScope.run(reference.tenantId(), () -> signing.sendCode(reference.letterId()));
    }

    @PostMapping("/sign")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sign(@PathVariable String token, @Valid @RequestBody SignInput input, HttpServletRequest http) {
        SignatureLinks.Reference reference = require(token);
        limit(reference, http);
        String agent = http.getHeader(HttpHeaders.USER_AGENT);
        checkCode(tenantScope.execute(reference.tenantId(),
                () -> signing.sign(reference.letterId(), input, http.getRemoteAddr(), agent)));
    }

    @PostMapping("/decline")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void decline(@PathVariable String token, @Valid @RequestBody DeclineInput input, HttpServletRequest http) {
        SignatureLinks.Reference reference = require(token);
        limit(reference, http);
        checkCode(tenantScope.execute(reference.tenantId(), () -> signing.decline(reference.letterId(), input)));
    }

    private void limit(SignatureLinks.Reference reference, HttpServletRequest http) {
        limiter.require("signature:ip:" + http.getRemoteAddr(), 30, Duration.ofHours(1));
        limiter.require("signature:letter:" + reference.letterId(), 10, Duration.ofHours(1));
    }

    /** Signalé après la transaction : l'essai raté doit rester compté. */
    private static void checkCode(boolean accepted) {
        if (!accepted) {
            throw ApiException.badRequest("signature.code_invalid", "Code incorrect ou périmé");
        }
    }

    private SignatureLinks.Reference require(String token) {
        return links.read(token)
                .orElseThrow(
                        () -> ApiException.notFound("signature.not_found", "Lien invalide ou proposition retirée"));
    }
}

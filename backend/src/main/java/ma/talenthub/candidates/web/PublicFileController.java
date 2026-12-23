package ma.talenthub.candidates.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.candidates.domain.FileTokens;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import ma.talenthub.shared.web.FileResponses;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Téléchargement d'un document par son lien signé, valable quelques minutes. */
@RestController
@Profile("api")
@Tag(name = "Candidats")
class PublicFileController {

    private final FileTokens tokens;
    private final Candidates candidates;
    private final TenantScope tenantScope;

    PublicFileController(FileTokens tokens, Candidates candidates, TenantScope tenantScope) {
        this.tokens = tokens;
        this.candidates = candidates;
        this.tenantScope = tenantScope;
    }

    @GetMapping("/api/v1/public/files/{token}")
    ResponseEntity<byte[]> download(@PathVariable String token) {
        FileTokens.Reference reference = tokens.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
        DocumentContent document = tenantScope.execute(reference.tenantId(),
                () -> candidates.document(reference.documentId()));
        return FileResponses.of(document.filename(), document.contentType(), document.content());
    }
}

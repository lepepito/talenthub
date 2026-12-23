package ma.talenthub.candidates.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.nio.charset.StandardCharsets;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.candidates.domain.FileTokens;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
        boolean pdf = MediaType.APPLICATION_PDF_VALUE.equals(document.contentType());
        boolean inline = pdf || document.contentType().startsWith("image/");
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(document.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                        .filename(document.filename(), StandardCharsets.UTF_8)
                        .build()
                        .toString());
        // Rien d'actif ne doit s'exécuter depuis un fichier envoyé par un candidat. Le lecteur PDF
        // du navigateur ne fonctionne pas dans un bac à sable, et un PDF n'exécute rien dans la page.
        if (!pdf) {
            response.header("Content-Security-Policy", "sandbox");
        }
        return response.body(document.content());
    }
}

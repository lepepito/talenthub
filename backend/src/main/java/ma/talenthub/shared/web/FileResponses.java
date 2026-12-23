package ma.talenthub.shared.web;

import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** En-têtes d'un fichier envoyé par quelqu'un : affiché s'il est inoffensif, sinon téléchargé. */
public final class FileResponses {

    private FileResponses() {
    }

    public static ResponseEntity<byte[]> of(String filename, String contentType, byte[] content) {
        boolean pdf = MediaType.APPLICATION_PDF_VALUE.equals(contentType);
        boolean inline = pdf || contentType.startsWith("image/");
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                                .filename(filename, StandardCharsets.UTF_8)
                                .build()
                                .toString());
        // Rien d'actif ne doit s'exécuter depuis un fichier envoyé. Le lecteur PDF du navigateur ne
        // fonctionne pas dans un bac à sable, et un PDF n'exécute rien dans la page.
        if (!pdf) {
            response.header("Content-Security-Policy", "sandbox");
        }
        return response.body(content);
    }
}

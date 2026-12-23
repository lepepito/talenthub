package ma.talenthub.shared.upload;

import java.io.IOException;
import java.util.Set;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Contrôle d'un fichier reçu : taille, type réel, antivirus. */
@Component
public class Uploads {

    public record Upload(String filename, DocumentType type, byte[] content) {
    }

    private static final long MAX_BYTES = 10 * 1024 * 1024;

    private final VirusScanner scanner;

    Uploads(VirusScanner scanner) {
        this.scanner = scanner;
    }

    public Upload check(MultipartFile file, Set<DocumentType> accepted) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("upload.missing", "Aucun fichier reçu");
        }
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.badRequest("upload.too_large", "Fichier trop volumineux (10 Mo au maximum)");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("upload.unreadable", "Fichier illisible");
        }
        DocumentType type = DocumentType.detect(content)
                .filter(accepted::contains)
                .orElseThrow(() -> ApiException.badRequest("upload.unsupported_type", "Format de fichier non accepté"));
        scanner.findThreat(content).ifPresent(threat -> {
            throw ApiException.badRequest("upload.infected", "Fichier refusé par l'antivirus");
        });
        return new Upload(cleanName(file.getOriginalFilename(), type), type, content);
    }

    /** Nom affichable : sans dossier ni caractère de contrôle, avec l'extension du type réel. */
    static String cleanName(String original, DocumentType type) {
        String name = original == null ? "" : original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>:|?*]", "").strip();
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        if (stem.isBlank()) {
            stem = "document";
        }
        if (stem.length() > 100) {
            stem = stem.substring(0, 100);
        }
        return stem + "." + type.extension();
    }
}

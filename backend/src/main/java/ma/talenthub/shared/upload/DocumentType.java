package ma.talenthub.shared.upload;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.Set;

/** Types de fichiers acceptés, reconnus à leur contenu et non à leur extension ni au type annoncé. */
public enum DocumentType {
    PDF("application/pdf", "pdf"),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg");

    /** Un CV : document ou photo. */
    public static final Set<DocumentType> CV_TYPES = Set.of(PDF, DOCX, PNG, JPEG);

    private final String mimeType;
    private final String extension;

    DocumentType(String mimeType, String extension) {
        this.mimeType = mimeType;
        this.extension = extension;
    }

    public String mimeType() {
        return mimeType;
    }

    public String extension() {
        return extension;
    }

    public static Optional<DocumentType> detect(byte[] content) {
        if (matches(content, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            return Optional.of(PDF);
        }
        if (matches(content, new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'})) {
            return Optional.of(PNG);
        }
        if (matches(content, new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            return Optional.of(JPEG);
        }
        // DOCX : une archive ZIP contenant le document principal de Word (noms stockés en clair).
        if (matches(content, new byte[] {'P', 'K', 3, 4})
                && BasicVirusScanner.indexOf(content, "word/document.xml".getBytes(StandardCharsets.US_ASCII)) > 0) {
            return Optional.of(DOCX);
        }
        return Optional.empty();
    }

    private static boolean matches(byte[] content, byte[] signature) {
        if (content.length < signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if (content[i] != signature[i]) {
                return false;
            }
        }
        return true;
    }
}

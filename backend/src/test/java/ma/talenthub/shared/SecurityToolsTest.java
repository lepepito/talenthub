package ma.talenthub.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import ma.talenthub.shared.upload.DocumentType;
import org.junit.jupiter.api.Test;

class SecurityToolsTest {

    @Test
    void theFileTypeComesFromTheContentNotTheName() {
        assertThat(DocumentType.detect("%PDF-1.7\n…".getBytes(StandardCharsets.UTF_8))).contains(DocumentType.PDF);
        assertThat(DocumentType.detect("PK\u0003\u0004…word/document.xml".getBytes(StandardCharsets.ISO_8859_1)))
                .contains(DocumentType.DOCX);
        assertThat(DocumentType.detect("PK\u0003\u0004 autre.txt".getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
        assertThat(DocumentType.detect("<html><script>".getBytes(StandardCharsets.UTF_8))).isEmpty();
    }
}

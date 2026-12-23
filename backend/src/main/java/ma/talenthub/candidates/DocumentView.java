package ma.talenthub.candidates;

import java.time.Instant;
import java.util.UUID;

public record DocumentView(UUID id, UUID candidateId, DocumentKind kind, String filename, String contentType,
        long size, Instant uploadedAt) {
}

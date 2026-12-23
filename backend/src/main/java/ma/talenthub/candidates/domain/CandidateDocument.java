package ma.talenthub.candidates.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.candidates.DocumentKind;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import ma.talenthub.shared.storage.FileStorage;

@Entity
@Table(name = "candidate_document")
public class CandidateDocument extends TenantOwnedEntity {

    private UUID candidateId;
    @Enumerated(EnumType.STRING)
    private DocumentKind kind;
    private String filename;
    private String contentType;
    private long sizeBytes;
    private String sha256;
    private String storageKey;

    protected CandidateDocument() {
    }

    CandidateDocument(UUID candidateId, DocumentKind kind, String filename, String contentType, long sizeBytes,
            String sha256) {
        this.candidateId = candidateId;
        this.kind = kind;
        this.filename = filename;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.storageKey = FileStorage.keyFor("documents", getId());
    }

    void moveTo(UUID candidate) {
        this.candidateId = candidate;
    }

    String storageKey() {
        return storageKey;
    }

    UUID candidateId() {
        return candidateId;
    }

    String filename() {
        return filename;
    }

    String contentType() {
        return contentType;
    }

    DocumentView toView() {
        return new DocumentView(getId(), candidateId, kind, filename, contentType, sizeBytes, getCreatedAt());
    }
}

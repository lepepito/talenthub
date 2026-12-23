package ma.talenthub.collaboration.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.upload.Uploads;

@Entity
@Table(name = "note_attachment")
class NoteAttachment extends TenantOwnedEntity {

    private UUID noteId;
    private String filename;
    private String contentType;
    private long sizeBytes;
    private String storageKey;

    protected NoteAttachment() {
    }

    NoteAttachment(UUID noteId, Uploads.Upload upload) {
        this.noteId = noteId;
        this.filename = upload.filename();
        this.contentType = upload.type().mimeType();
        this.sizeBytes = upload.content().length;
        this.storageKey = FileStorage.keyFor("notes", getId());
    }

    UUID noteId() {
        return noteId;
    }

    String filename() {
        return filename;
    }

    String contentType() {
        return contentType;
    }

    long sizeBytes() {
        return sizeBytes;
    }

    String storageKey() {
        return storageKey;
    }
}

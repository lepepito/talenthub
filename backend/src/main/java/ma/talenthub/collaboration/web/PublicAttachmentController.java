package ma.talenthub.collaboration.web;

import ma.talenthub.collaboration.domain.AttachmentDownloads;
import ma.talenthub.collaboration.domain.NoteService;
import ma.talenthub.shared.web.FileResponses;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class PublicAttachmentController {

    private final AttachmentDownloads downloads;

    PublicAttachmentController(AttachmentDownloads downloads) {
        this.downloads = downloads;
    }

    @GetMapping("/api/v1/public/attachments/{token}")
    ResponseEntity<byte[]> download(@PathVariable String token) {
        NoteService.Download file = downloads.read(token);
        return FileResponses.of(file.filename(), file.contentType(), file.content());
    }
}

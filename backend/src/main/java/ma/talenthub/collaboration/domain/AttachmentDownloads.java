package ma.talenthub.collaboration.domain;

import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Component;

/** Lit une pièce jointe à partir de son lien signé, sans jeton de connexion. */
@Component
public class AttachmentDownloads {

    private final AttachmentTokens tokens;
    private final NoteService notes;
    private final TenantScope tenantScope;

    AttachmentDownloads(AttachmentTokens tokens, NoteService notes, TenantScope tenantScope) {
        this.tokens = tokens;
        this.notes = notes;
        this.tenantScope = tenantScope;
    }

    public NoteService.Download read(String token) {
        AttachmentTokens.Reference reference = tokens.read(token)
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
        return tenantScope.execute(reference.tenantId(), () -> notes.download(reference.attachmentId()));
    }
}

package ma.talenthub.candidates.domain;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.shared.crypto.SignedTokens;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** Liens de téléchargement signés : entreprise, document et date d'expiration. */
@Component
public class FileTokens {

    public record Reference(UUID tenantId, UUID documentId) {
    }

    private static final String PURPOSE = "fichier";

    private final SignedTokens tokens;
    private final Clock clock;

    FileTokens(SignedTokens tokens, Clock clock) {
        this.tokens = tokens;
        this.clock = clock;
    }

    String create(UUID documentId, Instant expiresAt) {
        UUID tenantId = TenantContext.require();
        ByteBuffer payload = ByteBuffer.allocate(40)
                .putLong(tenantId.getMostSignificantBits()).putLong(tenantId.getLeastSignificantBits())
                .putLong(documentId.getMostSignificantBits()).putLong(documentId.getLeastSignificantBits())
                .putLong(expiresAt.getEpochSecond());
        return tokens.sign(PURPOSE, payload.array());
    }

    /** Vide si le lien est falsifié ou expiré. */
    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token).filter(bytes -> bytes.length == 40).flatMap(bytes -> {
            ByteBuffer payload = ByteBuffer.wrap(bytes);
            Reference reference = new Reference(new UUID(payload.getLong(), payload.getLong()),
                    new UUID(payload.getLong(), payload.getLong()));
            return payload.getLong() >= clock.instant().getEpochSecond() ? Optional.of(reference) : Optional.empty();
        });
    }
}

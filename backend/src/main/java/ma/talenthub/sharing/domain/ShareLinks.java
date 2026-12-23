package ma.talenthub.sharing.domain;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.crypto.SignedTokens;
import org.springframework.stereotype.Component;

/**
 * Lien envoyé au candidat pour répondre. Il reste valable après la réponse, pour reprendre son accord :
 * c'est l'état de la demande qui dit ce qu'on peut encore en faire.
 */
@Component
public class ShareLinks {

    public record Reference(UUID tenantId, UUID shareId) {
    }

    private static final String PURPOSE = "partage";

    private final SignedTokens tokens;
    private final UrlProperties urls;

    ShareLinks(SignedTokens tokens, UrlProperties urls) {
        this.tokens = tokens;
        this.urls = urls;
    }

    String url(CompanyView agency, UUID shareId) {
        ByteBuffer payload = ByteBuffer.allocate(32)
                .putLong(agency.id().getMostSignificantBits()).putLong(agency.id().getLeastSignificantBits())
                .putLong(shareId.getMostSignificantBits()).putLong(shareId.getLeastSignificantBits());
        String base = agency.careerDomain() != null ? "https://" + agency.careerDomain() : urls.careers();
        return base + "/partage/" + tokens.sign(PURPOSE, payload.array());
    }

    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token)
                .filter(bytes -> bytes.length == 32)
                .map(bytes -> {
                    ByteBuffer payload = ByteBuffer.wrap(bytes);
                    return new Reference(new UUID(payload.getLong(), payload.getLong()),
                            new UUID(payload.getLong(), payload.getLong()));
                });
    }
}

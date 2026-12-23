package ma.talenthub.hiring.domain;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.crypto.SignedTokens;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** Le lien personnel du candidat vers sa lettre : signé, et inutile sans le code reçu par e-mail. */
@Component
public class SignatureLinks {

    public record Reference(UUID tenantId, UUID letterId) {
    }

    private static final String PURPOSE = "signature";

    private final SignedTokens tokens;
    private final CompanyDirectory companies;
    private final UrlProperties urls;

    SignatureLinks(SignedTokens tokens, CompanyDirectory companies, UrlProperties urls) {
        this.tokens = tokens;
        this.companies = companies;
        this.urls = urls;
    }

    String url(UUID letterId) {
        CompanyView company = companies.get(TenantContext.require());
        String base = company.careerDomain() != null ? "https://" + company.careerDomain() : urls.careers();
        UUID tenantId = TenantContext.require();
        ByteBuffer payload = ByteBuffer.allocate(32)
                .putLong(tenantId.getMostSignificantBits()).putLong(tenantId.getLeastSignificantBits())
                .putLong(letterId.getMostSignificantBits()).putLong(letterId.getLeastSignificantBits());
        return base + "/signature/" + tokens.sign(PURPOSE, payload.array());
    }

    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token).filter(bytes -> bytes.length == 32).map(bytes -> {
            ByteBuffer payload = ByteBuffer.wrap(bytes);
            return new Reference(new UUID(payload.getLong(), payload.getLong()),
                    new UUID(payload.getLong(), payload.getLong()));
        });
    }
}

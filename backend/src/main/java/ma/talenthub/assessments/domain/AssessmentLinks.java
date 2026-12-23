package ma.talenthub.assessments.domain;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.crypto.SignedTokens;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** Le lien personnel du candidat vers son test. */
@Component
public class AssessmentLinks {

    public record Reference(UUID tenantId, UUID sessionId) {
    }

    private static final String PURPOSE = "test";

    private final SignedTokens tokens;
    private final CompanyDirectory companies;
    private final UrlProperties urls;

    AssessmentLinks(SignedTokens tokens, CompanyDirectory companies, UrlProperties urls) {
        this.tokens = tokens;
        this.companies = companies;
        this.urls = urls;
    }

    String url(UUID sessionId) {
        UUID tenantId = TenantContext.require();
        CompanyView company = companies.get(tenantId);
        String base = company.careerDomain() != null ? "https://" + company.careerDomain() : urls.careers();
        ByteBuffer payload = ByteBuffer.allocate(32)
                .putLong(tenantId.getMostSignificantBits()).putLong(tenantId.getLeastSignificantBits())
                .putLong(sessionId.getMostSignificantBits()).putLong(sessionId.getLeastSignificantBits());
        return base + "/test/" + tokens.sign(PURPOSE, payload.array());
    }

    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token).filter(bytes -> bytes.length == 32).map(bytes -> {
            ByteBuffer payload = ByteBuffer.wrap(bytes);
            return new Reference(new UUID(payload.getLong(), payload.getLong()),
                    new UUID(payload.getLong(), payload.getLong()));
        });
    }
}

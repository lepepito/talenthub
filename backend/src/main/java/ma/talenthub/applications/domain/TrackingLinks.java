package ma.talenthub.applications.domain;

import java.nio.ByteBuffer;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.crypto.SignedTokens;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** Liens de suivi sans compte : signés, et révocables en changeant la version de la candidature. */
@Component
public class TrackingLinks {

    public record Reference(UUID tenantId, UUID applicationId, int version) {
    }

    private static final String PURPOSE = "suivi";

    private final SignedTokens tokens;
    private final CompanyDirectory companies;
    private final UrlProperties urls;

    TrackingLinks(SignedTokens tokens, CompanyDirectory companies, UrlProperties urls) {
        this.tokens = tokens;
        this.companies = companies;
        this.urls = urls;
    }

    String url(JobApplication application) {
        CompanyView company = companies.get(TenantContext.require());
        String base = company.careerDomain() != null ? "https://" + company.careerDomain() : urls.careers();
        return base + "/suivi/" + token(application.getId(), application.getTrackingVersion());
    }

    private String token(UUID applicationId, int version) {
        UUID tenantId = TenantContext.require();
        ByteBuffer payload = ByteBuffer.allocate(36)
                .putLong(tenantId.getMostSignificantBits()).putLong(tenantId.getLeastSignificantBits())
                .putLong(applicationId.getMostSignificantBits()).putLong(applicationId.getLeastSignificantBits())
                .putInt(version);
        return tokens.sign(PURPOSE, payload.array());
    }

    public Optional<Reference> read(String token) {
        return tokens.verify(PURPOSE, token).filter(bytes -> bytes.length == 36).map(bytes -> {
            ByteBuffer payload = ByteBuffer.wrap(bytes);
            return new Reference(new UUID(payload.getLong(), payload.getLong()),
                    new UUID(payload.getLong(), payload.getLong()), payload.getInt());
        });
    }
}

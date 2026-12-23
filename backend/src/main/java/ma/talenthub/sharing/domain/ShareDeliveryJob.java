package ma.talenthub.sharing.domain;

import java.util.UUID;
import ma.talenthub.shared.jobs.JobHandler;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Transmet au client un profil dont la personne a accepté le partage. */
@Component
class ShareDeliveryJob implements JobHandler {

    static final String TYPE = "sharing.deliver";

    private final ShareService shares;
    private final TenantScope tenantScope;

    ShareDeliveryJob(ShareService shares, TenantScope tenantScope) {
        this.shares = shares;
        this.tenantScope = tenantScope;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        UUID shareId = UUID.fromString(payload.get("shareId").asString());
        tenantScope.run(TenantContext.require(), () -> shares.deliver(shareId));
    }
}

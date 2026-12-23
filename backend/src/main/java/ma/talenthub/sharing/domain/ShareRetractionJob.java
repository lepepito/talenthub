package ma.talenthub.sharing.domain;

import java.util.Optional;
import java.util.UUID;
import ma.talenthub.applications.Applications;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.shared.jobs.JobHandler;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * L'accord est retiré : le client efface la copie reçue. S'il avait ajouté la personne à une offre, la
 * candidature se ferme ; elle est effacée entièrement si le cabinet était sa seule raison d'être là.
 */
@Component
class ShareRetractionJob implements JobHandler {

    static final String TYPE = "sharing.retract";

    private final ReceivedProfileService received;
    private final Applications applications;
    private final Consents consents;
    private final DataRights dataRights;
    private final TenantScope tenantScope;

    ShareRetractionJob(ReceivedProfileService received, Applications applications, Consents consents,
            DataRights dataRights, TenantScope tenantScope) {
        this.received = received;
        this.applications = applications;
        this.consents = consents;
        this.dataRights = dataRights;
        this.tenantScope = tenantScope;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        UUID shareId = UUID.fromString(payload.get("shareId").asString());
        UUID clientId = UUID.fromString(payload.get("clientId").asString());
        Optional<ReceivedProfileService.Retraction> retraction =
                tenantScope.execute(clientId, () -> received.retract(shareId));
        retraction.ifPresent(r -> {
            if (r.erase()) {
                TenantContext.run(clientId, () -> dataRights.erase(r.candidateId(), Erasure.REQUEST));
            } else {
                tenantScope.run(clientId, () -> {
                    applications.retractReferred(r.applicationId());
                    consents.withdraw(r.candidateId(), ConsentPurpose.AGENCY_SHARING);
                });
            }
        });
    }
}

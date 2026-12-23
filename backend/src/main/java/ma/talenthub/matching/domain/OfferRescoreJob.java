package ma.talenthub.matching.domain;

import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.shared.jobs.JobHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Recalcule les scores d'une offre, une candidature par transaction. Les CV jamais lus (déposés avant
 * le classement) sont mis en file d'analyse, qui les notera à son tour.
 */
@Component
public class OfferRescoreJob implements JobHandler {

    public static final String TYPE = "offer.rescore";

    private final MatchingService matching;
    private final Applications applications;
    private final CvAnalyses analyses;

    OfferRescoreJob(MatchingService matching, Applications applications, CvAnalyses analyses) {
        this.matching = matching;
        this.applications = applications;
        this.analyses = analyses;
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public void handle(JsonNode payload) {
        UUID offerId = UUID.fromString(payload.path("offerId").asString());
        for (ApplicationRef application : applications.byOffer(offerId)) {
            if (application.documentId() == null) {
                continue;
            }
            if (analyses.find(application.documentId()).isEmpty()) {
                analyses.request(application.documentId());
            } else {
                matching.compute(application.id());
            }
        }
    }
}

package ma.talenthub.matching.domain;

import java.util.Map;
import ma.talenthub.applications.ApplicationReceived;
import ma.talenthub.applications.Applications;
import ma.talenthub.offers.OfferCriteriaChanged;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvAnalyzed;
import ma.talenthub.shared.jobs.JobQueue;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Note les candidatures quand leur CV vient d'être lu, ou quand les critères de l'offre changent. */
@Component
class MatchingListener {

    private final MatchingService matching;
    private final Applications applications;
    private final CvAnalyses analyses;
    private final JobQueue jobs;

    MatchingListener(MatchingService matching, Applications applications, CvAnalyses analyses, JobQueue jobs) {
        this.matching = matching;
        this.applications = applications;
        this.analyses = analyses;
        this.jobs = jobs;
    }

    /** Un CV déjà lu, repris du profil du candidat, ne sera pas relu : la note se calcule dès maintenant. */
    @EventListener
    void onApplicationReceived(ApplicationReceived event) {
        boolean read = event.documentId() != null && analyses.find(event.documentId())
                .filter(a -> a.status() != CvAnalysisView.Status.PENDING)
                .isPresent();
        if (read) {
            jobs.enqueue(ApplicationScoreJob.TYPE, Map.of("applicationId", event.applicationId().toString()));
        }
    }

    /**
     * Après une correction à la main, le recruteur attend le nouveau score : il est calculé tout de
     * suite. Après une lecture automatique, il l'est dans sa propre tâche, pour qu'un échec du calcul
     * ne fasse jamais perdre la lecture du CV.
     */
    @EventListener
    void onCvAnalyzed(CvAnalyzed event) {
        applications.byDocument(event.documentId()).forEach(application -> {
            if (event.corrected()) {
                matching.compute(application.id());
            } else {
                jobs.enqueue(ApplicationScoreJob.TYPE, Map.of("applicationId", application.id().toString()));
            }
        });
    }

    /** Une offre peut avoir des centaines de candidatures : le recalcul part en tâche de fond. */
    @EventListener
    void onCriteriaChanged(OfferCriteriaChanged event) {
        jobs.enqueue(OfferRescoreJob.TYPE, Map.of("offerId", event.offerId().toString()));
    }
}

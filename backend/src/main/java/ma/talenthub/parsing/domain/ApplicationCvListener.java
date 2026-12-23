package ma.talenthub.parsing.domain;

import ma.talenthub.applications.ApplicationReceived;
import ma.talenthub.parsing.CvAnalyses;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Chaque CV reçu est mis en file d'analyse, dans la transaction de la candidature. */
@Component
class ApplicationCvListener {

    private final CvAnalyses analyses;

    ApplicationCvListener(CvAnalyses analyses) {
        this.analyses = analyses;
    }

    @EventListener
    void onApplicationReceived(ApplicationReceived event) {
        if (event.documentId() != null) {
            analyses.request(event.documentId());
        }
    }
}

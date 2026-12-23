package ma.talenthub.assessments.domain;

import java.util.List;
import ma.talenthub.applications.ApplicationClosed;
import ma.talenthub.applications.ApplicationsMerged;
import ma.talenthub.applications.TestStageEntered;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Les tests suivent la candidature : envoi à l'étape prévue, arrêt à la clôture, fusion. */
@Component
class AssessmentLifecycleListener {

    private final SessionService service;
    private final AssessmentSessionRepository sessions;

    AssessmentLifecycleListener(SessionService service, AssessmentSessionRepository sessions) {
        this.service = service;
        this.sessions = sessions;
    }

    @EventListener
    void on(TestStageEntered event) {
        service.sendForStage(event.applicationId(), event.stageId(), event.assessmentId());
    }

    /** Candidature refusée ou retirée : le lien ne permet plus de passer le test. */
    @EventListener
    void on(ApplicationClosed event) {
        sessions.findByApplicationIdOrderByCreatedAtDesc(event.applicationId()).forEach(AssessmentSession::cancel);
    }

    @EventListener
    void on(ApplicationsMerged event) {
        List<AssessmentSession> moved =
                sessions.findByApplicationIdOrderByCreatedAtDesc(event.mergedApplicationId());
        List<AssessmentSession> kept = sessions.findByApplicationIdOrderByCreatedAtDesc(event.keptApplicationId());
        for (AssessmentSession session : moved) {
            // Jamais deux envois ouverts du même test : celui de la candidature gardée prime.
            if (session.open() && kept.stream()
                    .anyMatch(k -> k.open() && k.assessmentId().equals(session.assessmentId()))) {
                session.cancel();
            }
            session.moveTo(event.keptApplicationId());
        }
    }
}

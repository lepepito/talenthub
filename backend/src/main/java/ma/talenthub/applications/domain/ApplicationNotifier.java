package ma.talenthub.applications.domain;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import org.springframework.stereotype.Component;

/** Messages aux candidats, avec les variables de leur candidature. */
@Component
class ApplicationNotifier {

    private final Messaging messaging;
    private final TrackingLinks links;

    ApplicationNotifier(Messaging messaging, TrackingLinks links) {
        this.messaging = messaging;
        this.links = links;
    }

    /** Ne fait rien pour un candidat sans adresse (ajout manuel). */
    void notify(String template, JobApplication application, CandidateView candidate, OfferView offer,
            String stageName, UUID sentBy) {
        if (candidate.email() != null) {
            messaging.sendTemplate(template, envelope(application, candidate, offer, stageName, sentBy));
        }
    }

    /** E-mail d'arrivée dans une étape ; un modèle supprimé depuis son réglage est ignoré. */
    void notifyStage(Stage stage, JobApplication application, CandidateView candidate, OfferView offer, UUID sentBy) {
        if (stage.getEmailTemplate() != null && messaging.templateExists(stage.getEmailTemplate())) {
            notify(stage.getEmailTemplate(), application, candidate, offer, stage.getName(), sentBy);
        }
    }

    void write(String subject, String body, JobApplication application, CandidateView candidate, OfferView offer,
            String stageName, UUID sentBy) {
        messaging.send(subject, body, envelope(application, candidate, offer, stageName, sentBy));
    }

    private Messaging.Envelope envelope(JobApplication application, CandidateView candidate, OfferView offer,
            String stageName, UUID sentBy) {
        Translation translation = offer.translations().get(application.getLocale());
        Map<String, String> variables = new HashMap<>();
        variables.put("candidate.firstName", candidate.firstName());
        variables.put("candidate.lastName", candidate.lastName());
        variables.put("offer.title", translation == null ? offer.title() : translation.title());
        variables.put("trackingUrl", links.url(application));
        if (stageName != null) {
            variables.put("stage.name", stageName);
        }
        String name = (candidate.firstName() + " " + candidate.lastName()).strip();
        return new Messaging.Envelope(candidate.email(), name, application.getLocale(), application.getId(),
                candidate.id(), variables, sentBy);
    }
}

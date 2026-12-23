package ma.talenthub.offers.domain;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.ApprovalStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import org.springframework.stereotype.Component;

/** Prévient la personne qui doit décider, puis la personne qui a demandé. */
@Component
class ApprovalNotifier {

    private final Messaging messaging;
    private final UserDirectory users;
    private final UrlProperties urls;

    ApprovalNotifier(Messaging messaging, UserDirectory users, UrlProperties urls) {
        this.messaging = messaging;
        this.users = users;
        this.urls = urls;
    }

    void requested(OfferApproval approval, OfferView offer, UUID sender) {
        ApprovalStep step = approval.getSteps().get(approval.currentStep().orElseThrow());
        String link = urls.recruiter() + "/validations/" + approval.getId();
        send(Messaging.STAFF_APPROVAL_REQUESTED, step.approverId(), offer,
                Map.of("stage.name", step.name(), "recruiterUrl", link), sender);
    }

    void decided(OfferApproval approval, OfferView offer, UUID decider) {
        boolean approved = approval.getStatus() == ApprovalStatus.APPROVED;
        // La dernière étape décidée porte le motif d'un refus.
        ApprovalStep last = approval.getSteps().stream()
                .filter(s -> s.decidedAt() != null)
                .reduce((first, second) -> second)
                .orElseThrow();
        Map<String, String> variables = new HashMap<>();
        variables.put("stage.name", last.name());
        variables.put("approval.comment", last.comment() == null ? "" : last.comment());
        variables.put("recruiterUrl", urls.recruiter() + "/offres/" + offer.id());
        send(approved ? Messaging.STAFF_APPROVAL_GRANTED : Messaging.STAFF_APPROVAL_REFUSED,
                approval.getRequestedBy(), offer, variables, decider);
    }

    private void send(String template, UUID recipient, OfferView offer, Map<String, String> variables, UUID sender) {
        UserView person = users.byIds(List.of(recipient)).get(recipient);
        if (person == null || !person.active()) {
            return;
        }
        String language = language(person.locale());
        Translation translation = offer.translations().get(language);
        Map<String, String> values = new HashMap<>(variables);
        values.put("offer.title", translation == null ? offer.title() : translation.title());
        messaging.sendTemplate(template, new Messaging.Envelope(person.email(), person.fullName(), language, null,
                null, values, sender));
    }

    private static String language(String locale) {
        if (locale != null && locale.startsWith("ar")) {
            return "ar";
        }
        return locale != null && locale.startsWith("en") ? "en" : "fr";
    }
}

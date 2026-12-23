package ma.talenthub.collaboration.domain;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import org.springframework.stereotype.Component;

/**
 * Prévient les collègues cités. La note n'est pas recopiée dans l'e-mail : elle se lit dans
 * l'application, où l'accès est contrôlé.
 */
@Component
class NoteNotifier {

    private final Messaging messaging;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UrlProperties urls;

    NoteNotifier(Messaging messaging, Candidates candidates, OfferCatalog offers, UrlProperties urls) {
        this.messaging = messaging;
        this.candidates = candidates;
        this.offers = offers;
        this.urls = urls;
    }

    void mentioned(Collection<UserView> colleagues, ApplicationRef application, UUID authorId) {
        CandidateView candidate = candidates.get(application.candidateId());
        OfferView offer = offers.get(application.offerId());
        String link = urls.recruiter() + "/offres/" + offer.id() + "?candidature=" + application.id()
                + "&onglet=notes";
        for (UserView colleague : colleagues) {
            String language = language(colleague.locale());
            Translation translation = offer.translations().get(language);
            // Lié au candidat pour disparaître avec ses données, mais pas à l'historique des échanges.
            messaging.sendTemplate(Messaging.STAFF_MENTION, new Messaging.Envelope(colleague.email(),
                    colleague.fullName(), language, null, candidate.id(),
                    Map.of("candidate.firstName", candidate.firstName(),
                            "candidate.lastName", candidate.lastName(),
                            "offer.title", translation == null ? offer.title() : translation.title(),
                            "recruiterUrl", link),
                    authorId));
        }
    }

    private static String language(String locale) {
        if (locale != null && locale.startsWith("ar")) {
            return "ar";
        }
        return locale != null && locale.startsWith("en") ? "en" : "fr";
    }
}

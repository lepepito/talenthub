package ma.talenthub.hiring.domain;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import org.springframework.stereotype.Component;

/** E-mails de la décision et de la signature, à l'équipe et au candidat. */
@Component
class HiringNotifier {

    private final Messaging messaging;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final UrlProperties urls;

    HiringNotifier(Messaging messaging, Candidates candidates, OfferCatalog offers, UserDirectory users,
            UrlProperties urls) {
        this.messaging = messaging;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.urls = urls;
    }

    void decisionRequested(ApplicationRef application, UserView person, UUID sender) {
        toStaff(Messaging.STAFF_DECISION_REQUESTED, application, person,
                "/offres/" + application.offerId() + "?candidature=" + application.id() + "&onglet=decision", sender);
    }

    /** La personne qui a préparé la lettre apprend la réponse du candidat. */
    void letterAnswered(ApplicationRef application, UUID author, boolean signed) {
        UserView person = users.byIds(List.of(author)).get(author);
        if (person == null || !person.active()) {
            return;
        }
        toStaff(signed ? Messaging.STAFF_LETTER_SIGNED : Messaging.STAFF_LETTER_DECLINED, application, person,
                "/offres/" + application.offerId() + "?candidature=" + application.id() + "&onglet=decision", null);
    }

    void letterSent(ApplicationRef application, String signatureUrl, LocalDate respondBy, String locale,
            UUID sender) {
        String date = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(formatting(locale))
                .format(respondBy);
        toCandidate(Messaging.OFFER_LETTER, application, locale,
                Map.of("signatureUrl", signatureUrl, "letter.respondBy", date), Set.of("signatureUrl"), sender);
    }

    void signatureCode(ApplicationRef application, String code, String locale) {
        toCandidate(Messaging.OFFER_LETTER_CODE, application, locale, Map.of("signature.code", code),
                Set.of("signature.code"), null);
    }

    void signedCopy(ApplicationRef application, String signatureUrl, String locale) {
        toCandidate(Messaging.OFFER_LETTER_SIGNED, application, locale, Map.of("signatureUrl", signatureUrl),
                Set.of("signatureUrl"), null);
    }

    /** Liens et codes restent masqués dans l'historique : l'équipe ne peut pas signer à sa place. */
    private void toCandidate(String template, ApplicationRef application, String locale, Map<String, String> extra,
            Set<String> secrets, UUID sender) {
        CandidateView candidate = candidates.get(application.candidateId());
        Map<String, String> variables = new HashMap<>(extra);
        variables.put("candidate.firstName", candidate.firstName());
        variables.put("offer.title", title(offers.get(application.offerId()), locale));
        messaging.sendConfidential(template, new Messaging.Envelope(candidate.email(),
                (candidate.firstName() + " " + candidate.lastName()).strip(), locale, application.id(),
                candidate.id(), variables, sender), secrets);
    }

    private void toStaff(String template, ApplicationRef application, UserView person, String path, UUID sender) {
        CandidateView candidate = candidates.get(application.candidateId());
        String language = language(person.locale());
        Map<String, String> variables = Map.of("candidate.firstName", candidate.firstName(),
                "candidate.lastName", candidate.lastName(),
                "offer.title", title(offers.get(application.offerId()), language),
                "recruiterUrl", urls.recruiter() + path);
        // Lié au candidat, pour disparaître avec ses données, mais pas à l'historique de la candidature.
        messaging.sendTemplate(template, new Messaging.Envelope(person.email(), person.fullName(), language, null,
                candidate.id(), variables, sender));
    }

    static String title(OfferView offer, String locale) {
        Translation translation = offer.translations().get(language(locale));
        return translation == null ? offer.title() : translation.title();
    }

    static String language(String locale) {
        if (locale != null && locale.startsWith("ar")) {
            return "ar";
        }
        return locale != null && locale.startsWith("en") ? "en" : "fr";
    }

    static Locale formatting(String locale) {
        return switch (language(locale)) {
            case "ar" -> Locale.of("ar", "MA");
            case "en" -> Locale.UK;
            default -> Locale.FRANCE;
        };
    }
}

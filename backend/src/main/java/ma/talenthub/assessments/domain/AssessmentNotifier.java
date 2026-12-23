package ma.talenthub.assessments.domain;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** E-mails des tests : l'invitation au candidat, la copie à corriger à l'équipe. */
@Component
class AssessmentNotifier {

    private final Messaging messaging;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final CompanyDirectory companies;
    private final UrlProperties urls;

    AssessmentNotifier(Messaging messaging, Candidates candidates, OfferCatalog offers, UserDirectory users,
            CompanyDirectory companies, UrlProperties urls) {
        this.messaging = messaging;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.companies = companies;
        this.urls = urls;
    }

    /** Le lien reste masqué dans l'historique : l'équipe ne peut pas passer le test à sa place. */
    void invitation(AssessmentSession session, ApplicationRef application, String url) {
        CandidateView candidate = candidates.get(application.candidateId());
        String locale = session.locale();
        ZoneId zone = ZoneId.of(companies.get(TenantContext.require()).timezone());
        String expires = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(formatting(locale))
                .format(LocalDate.ofInstant(session.expiresAt(), zone));
        Map<String, String> variables = new HashMap<>();
        variables.put("candidate.firstName", candidate.firstName());
        variables.put("offer.title", title(offers.get(application.offerId()), locale));
        variables.put("test.title", session.content().title());
        variables.put("test.duration", String.valueOf(session.durationMinutes()));
        variables.put("test.expires", expires);
        variables.put("testUrl", url);
        messaging.sendConfidential(Messaging.ASSESSMENT_INVITATION, new Messaging.Envelope(candidate.email(),
                (candidate.firstName() + " " + candidate.lastName()).strip(), locale, application.id(),
                candidate.id(), variables, session.sentBy()), Set.of("testUrl"));
    }

    /** La personne qui a envoyé le test, sinon le recruteur ou le responsable de l'offre. */
    void toGrade(AssessmentSession session, ApplicationRef application) {
        OfferView offer = offers.get(application.offerId());
        List<UUID> wanted = Stream.of(session.sentBy(), offer.recruiterId(), offer.managerId())
                .filter(Objects::nonNull)
                .toList();
        Map<UUID, UserView> found = users.byIds(wanted);
        wanted.stream().map(found::get).filter(u -> u != null && u.active()).findFirst().ifPresent(person -> {
            CandidateView candidate = candidates.get(application.candidateId());
            String language = language(person.locale());
            Map<String, String> variables = Map.of("candidate.firstName", candidate.firstName(),
                    "candidate.lastName", candidate.lastName(),
                    "offer.title", title(offer, language),
                    "test.title", session.content().title(),
                    "recruiterUrl", urls.recruiter() + "/offres/" + offer.id() + "?candidature=" + application.id()
                            + "&onglet=evaluations");
            // Lié au candidat, pour disparaître avec ses données, mais pas à l'historique de la candidature.
            messaging.sendTemplate(Messaging.STAFF_ASSESSMENT_SUBMITTED, new Messaging.Envelope(person.email(),
                    person.fullName(), language, null, candidate.id(), variables, null));
        });
    }

    static String title(OfferView offer, String locale) {
        Translation translation = offer.translations().get(language(locale));
        return translation == null ? offer.title() : translation.title();
    }

    private static String language(String locale) {
        if (locale != null && locale.startsWith("ar")) {
            return "ar";
        }
        return locale != null && locale.startsWith("en") ? "en" : "fr";
    }

    private static Locale formatting(String locale) {
        return switch (language(locale)) {
            case "ar" -> Locale.of("ar", "MA");
            case "en" -> Locale.UK;
            default -> Locale.FRANCE;
        };
    }
}

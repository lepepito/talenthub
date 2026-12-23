package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.interviews.InterviewMode;
import ma.talenthub.interviews.caldav.ICalendars;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.stereotype.Component;

/** E-mails d'entretien, au candidat et à l'équipe, avec l'invitation d'agenda. */
@Component
class InterviewNotifier {

    /** Ce qu'il faut pour écrire à propos d'un entretien. */
    record Context(Interview interview, ApplicationRef application, CandidateView candidate, OfferView offer,
            CompanyView company) {

        String candidateName() {
            return (candidate.firstName() + " " + candidate.lastName()).strip();
        }
    }

    private final Messaging messaging;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final UrlProperties urls;
    private final Clock clock;

    InterviewNotifier(Messaging messaging, Applications applications, Candidates candidates, OfferCatalog offers,
            CompanyDirectory companies, UserDirectory users, UrlProperties urls, Clock clock) {
        this.messaging = messaging;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.companies = companies;
        this.users = users;
        this.urls = urls;
        this.clock = clock;
    }

    Context context(Interview interview) {
        ApplicationRef application = applications.find(interview.applicationId()).orElseThrow();
        return new Context(interview, application, candidates.get(application.candidateId()),
                offers.get(application.offerId()), companies.get(TenantContext.require()));
    }

    String recruiterUrl(Context context) {
        return urls.recruiter() + "/offres/" + context.offer().id() + "?candidature=" + context.application().id();
    }

    /** Le fuseau dans lequel parler au candidat : le sien s'il est connu, sinon celui de l'entreprise. */
    static ZoneId candidateZone(Context context) {
        String zone = context.interview().candidateTimeZone();
        return ZoneId.of(zone != null ? zone : context.company().timezone());
    }

    /** @param cancelledAt horaire confirmé auparavant, à retirer de l'agenda du candidat, ou {@code null} */
    void proposed(Context context, List<InterviewSlot> slots, Instant cancelledAt, UUID sentBy) {
        String locale = context.application().locale();
        ZoneId zone = candidateZone(context);
        Map<String, String> variables = candidateVariables(context, locale, zone);
        variables.put("interview.slots", slots.stream()
                .map(slot -> "• " + Wording.date(slot.startsAt(), zone, locale))
                .collect(Collectors.joining("\n")));
        variables.put("interview.note", context.interview().note() == null ? "" : context.interview().note());
        toCandidate(context, Messaging.INTERVIEW_PROPOSED, variables,
                cancelledAt == null ? null : invitation(context, true, cancelledAt), sentBy);
    }

    void confirmed(Context context, UUID sentBy) {
        String locale = context.application().locale();
        toCandidate(context, Messaging.INTERVIEW_CONFIRMED,
                candidateVariables(context, locale, candidateZone(context)), invitation(context, false), sentBy);
    }

    void reminder(Context context) {
        String locale = context.application().locale();
        toCandidate(context, Messaging.INTERVIEW_REMINDER,
                candidateVariables(context, locale, candidateZone(context)), null, null);
    }

    /** @param at horaire annulé, ou {@code null} si seuls des créneaux étaient proposés */
    void cancelled(Context context, Instant at, UUID sentBy) {
        String locale = context.application().locale();
        Map<String, String> variables = candidateVariables(context, locale, candidateZone(context));
        variables.put("interview.date", at == null ? "" : Wording.date(at, candidateZone(context), locale));
        toCandidate(context, Messaging.INTERVIEW_CANCELLED, variables,
                at == null ? null : invitation(context, true, at), sentBy);
    }

    /** Confirmation aux intervenants sans agenda relié, et au recruteur. */
    void staffConfirmed(Context context, List<UUID> recipients, List<UUID> withoutCalendar) {
        Map<UUID, UserView> people = users.byIds(recipients);
        recipients.forEach(id -> {
            UserView user = people.get(id);
            if (user != null) {
                Map<String, String> variables = staffVariables(context, user, context.interview().startsAt());
                toStaff(context, user, Messaging.STAFF_INTERVIEW_CONFIRMED, variables,
                        withoutCalendar.contains(id) ? staffInvitation(context, false, context.interview().startsAt())
                                : null);
            }
        });
    }

    void staffCancelled(Context context, List<UUID> recipients, List<UUID> withoutCalendar, Instant at) {
        Map<UUID, UserView> people = users.byIds(recipients);
        recipients.forEach(id -> {
            UserView user = people.get(id);
            if (user != null) {
                toStaff(context, user, Messaging.STAFF_INTERVIEW_CANCELLED, staffVariables(context, user, at),
                        at != null && withoutCalendar.contains(id) ? staffInvitation(context, true, at) : null);
            }
        });
    }

    /**
     * Entretien annulé parce que les données du candidat sont effacées : le message ne le nomme pas, et
     * l'invitation jointe, anonyme, retire l'événement des agendas non reliés.
     */
    void staffErased(Context context, List<UUID> recipients, List<UUID> withoutCalendar, Instant at) {
        Interview interview = context.interview();
        users.byIds(recipients).values().forEach(user -> {
            Messaging.Invitation invitation = null;
            if (withoutCalendar.contains(user.id())) {
                ICalendars.Entry entry = new ICalendars.Entry(interview.uid(), interview.sequence(), at,
                        at.plusSeconds(interview.durationMinutes() * 60L), Wording.erasedSubject(user.locale()), null,
                        null, null, true);
                invitation = new Messaging.Invitation("CANCEL", ICalendars.write(entry, "CANCEL", clock.instant()));
            }
            anonymously(context, user, Messaging.STAFF_INTERVIEW_ERASED, at, invitation);
        });
    }

    /** L'événement d'un candidat effacé n'a pas pu être retiré d'un agenda : à faire à la main. */
    void staffCalendarCleanup(Context context, List<UUID> recipients, Instant at) {
        users.byIds(recipients).values()
                .forEach(user -> anonymously(context, user, Messaging.STAFF_CALENDAR_CLEANUP, at, null));
    }

    private void anonymously(Context context, UserView user, String template, Instant at,
            Messaging.Invitation invitation) {
        Map<String, String> variables = new HashMap<>();
        variables.put("offer.title", offerTitle(context, user.locale()));
        variables.put("interview.date",
                at == null ? "" : Wording.date(at, ZoneId.of(context.company().timezone()), user.locale()));
        messaging.sendTemplate(template, new Messaging.Envelope(user.email(), user.fullName(),
                Wording.language(user.locale()), null, null, variables, null), invitation);
    }

    void staffAttention(Context context, UUID recipient, String reasonFr, String reasonAr, String reasonEn) {
        UserView user = users.byIds(List.of(recipient)).get(recipient);
        if (user == null) {
            return;
        }
        Map<String, String> variables = staffVariables(context, user, context.interview().startsAt());
        variables.put("interview.reason", switch (Wording.language(user.locale())) {
            case "ar" -> reasonAr;
            case "en" -> reasonEn;
            default -> reasonFr;
        });
        toStaff(context, user, Messaging.STAFF_INTERVIEW_ATTENTION, variables, null);
    }

    /** Événement écrit dans l'agenda d'un intervenant. */
    ICalendars.Entry calendarEntry(Context context, Instant start, Instant end, boolean cancelled) {
        Interview interview = context.interview();
        String name = context.candidateName();
        String link = recruiterUrl(context);
        String description = "Fiche du candidat : " + link
                + (interview.mode() == InterviewMode.VIDEO ? "\nVisioconférence : " + interview.location() : "");
        return new ICalendars.Entry(interview.uid(), interview.sequence(), start, end,
                "Entretien : " + name + " (" + context.offer().title() + ")", description, place(context, "fr"), link,
                cancelled);
    }

    /** Invitation jointe à un e-mail au candidat. */
    Messaging.Invitation invitation(Context context, boolean cancelled) {
        return invitation(context, cancelled, context.interview().startsAt());
    }

    private Messaging.Invitation invitation(Context context, boolean cancelled, Instant start) {
        Interview interview = context.interview();
        String locale = context.application().locale();
        Instant end = start.plusSeconds(interview.durationMinutes() * 60L);
        String tracking = applications.trackingUrl(context.application().id());
        ICalendars.Entry entry = new ICalendars.Entry(interview.uid(), interview.sequence(), start, end,
                Wording.subjectFor(offerTitle(context, locale), context.company().name(), locale), tracking,
                place(context, locale), tracking, cancelled);
        String method = cancelled ? "CANCEL" : "PUBLISH";
        return new Messaging.Invitation(method, ICalendars.write(entry, method, clock.instant()));
    }

    private Messaging.Invitation staffInvitation(Context context, boolean cancelled, Instant start) {
        Instant end = start.plusSeconds(context.interview().durationMinutes() * 60L);
        String method = cancelled ? "CANCEL" : "PUBLISH";
        return new Messaging.Invitation(method,
                ICalendars.write(calendarEntry(context, start, end, cancelled), method, clock.instant()));
    }

    /** Lien, adresse ou rappel téléphonique ; {@code null} si rien n'est à préciser. */
    private String place(Context context, String locale) {
        Interview interview = context.interview();
        if (interview.mode() == InterviewMode.PHONE) {
            return Wording.phoneNotice(context.candidate().phone(), locale);
        }
        return interview.location();
    }

    private Map<String, String> candidateVariables(Context context, String locale, ZoneId zone) {
        Interview interview = context.interview();
        Map<String, String> variables = new HashMap<>();
        variables.put("candidate.firstName", context.candidate().firstName());
        variables.put("candidate.lastName", context.candidate().lastName());
        variables.put("offer.title", offerTitle(context, locale));
        variables.put("trackingUrl", applications.trackingUrl(context.application().id()));
        variables.put("interview.duration", Wording.duration(interview.durationMinutes(), locale));
        variables.put("interview.mode", Wording.mode(interview.mode(), locale));
        String place = place(context, locale);
        variables.put("interview.place", place == null ? "" : place);
        if (interview.startsAt() != null) {
            variables.put("interview.date", Wording.date(interview.startsAt(), zone, locale));
        }
        return variables;
    }

    private Map<String, String> staffVariables(Context context, UserView user, Instant at) {
        String locale = user.locale();
        Map<String, String> variables = candidateVariables(context, locale, ZoneId.of(context.company().timezone()));
        variables.put("interview.date",
                at == null ? "" : Wording.date(at, ZoneId.of(context.company().timezone()), locale));
        variables.put("recruiterUrl", recruiterUrl(context));
        return variables;
    }

    private static String offerTitle(Context context, String locale) {
        Translation translation = context.offer().translations().get(locale);
        return translation == null ? context.offer().title() : translation.title();
    }

    /** Sans adresse (candidat ajouté à la main), le recruteur prévient lui-même. */
    private void toCandidate(Context context, String template, Map<String, String> variables,
            Messaging.Invitation invitation, UUID sentBy) {
        CandidateView candidate = context.candidate();
        if (candidate.email() == null) {
            return;
        }
        messaging.sendTemplate(template, new Messaging.Envelope(candidate.email(), context.candidateName(),
                context.application().locale(), context.application().id(), candidate.id(), variables, sentBy),
                invitation);
    }

    /**
     * Les messages à l'équipe ne sont pas rangés dans l'historique de la candidature. Ils restent liés au
     * candidat, qu'ils nomment, pour être effacés avec ses données.
     */
    private void toStaff(Context context, UserView user, String template, Map<String, String> variables,
            Messaging.Invitation invitation) {
        messaging.sendTemplate(template, new Messaging.Envelope(user.email(), user.fullName(),
                Wording.language(user.locale()), null, context.candidate().id(), variables, null), invitation);
    }

    static List<UUID> distinct(UUID first, List<UUID> others) {
        List<UUID> result = new ArrayList<>(others);
        if (first != null && !result.contains(first)) {
            result.addFirst(first);
        }
        return result;
    }
}

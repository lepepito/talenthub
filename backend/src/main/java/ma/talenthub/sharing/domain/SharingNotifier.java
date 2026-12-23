package ma.talenthub.sharing.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantScope;
import org.springframework.stereotype.Component;

/** Les messages du partage. Ceux destinés à un client partent de son espace, sous son nom. */
@Component
class SharingNotifier {

    enum Answer {
        ACCEPTED,
        DECLINED,
        WITHDRAWN
    }

    private static final Map<Answer, Map<String, String>> ANSWERS = Map.of(
            Answer.ACCEPTED, Map.of("fr", "a accepté", "en", "accepted", "ar", "وافق على"),
            Answer.DECLINED, Map.of("fr", "a refusé", "en", "declined", "ar", "رفض"),
            Answer.WITHDRAWN, Map.of("fr", "a retiré son accord pour", "en", "withdrew consent for",
                    "ar", "سحب موافقته على"));

    private final Messaging messaging;
    private final UserDirectory users;
    private final TenantScope tenantScope;
    private final UrlProperties urls;

    SharingNotifier(Messaging messaging, UserDirectory users, TenantScope tenantScope, UrlProperties urls) {
        this.messaging = messaging;
        this.users = users;
        this.tenantScope = tenantScope;
        this.urls = urls;
    }

    void partnershipInvited(UUID clientId, String agencyName, CurrentUser sender) {
        tenantScope.run(clientId, () -> staff(Set.of(Role.COMPANY_ADMIN)).forEach(member -> messaging.sendTemplate(
                Messaging.STAFF_PARTNERSHIP_INVITED, envelope(member, Map.of(
                        "agency.name", agencyName, "recruiterUrl", urls.recruiter() + "/profils-recus")))));
    }

    /** À appeler dans l'espace du client. */
    void profileReceived(String agencyName) {
        staff(Set.of(Role.COMPANY_ADMIN, Role.RECRUITER)).forEach(member -> messaging.sendTemplate(
                Messaging.STAFF_PROFILE_RECEIVED, envelope(member, Map.of(
                        "agency.name", agencyName, "recruiterUrl", urls.recruiter() + "/profils-recus"))));
    }

    void requested(CandidateView candidate, UUID applicationId, String clientName, String url, UUID sentBy) {
        messaging.sendConfidential(Messaging.AGENCY_SHARE_REQUEST, new Messaging.Envelope(candidate.email(),
                name(candidate), candidate.locale() == null ? "fr" : candidate.locale(), applicationId,
                candidate.id(), Map.of("candidate.firstName", candidate.firstName(), "client.name", clientName,
                        "shareUrl", url), sentBy), Set.of("shareUrl"));
    }

    /** La personne qui a fait la demande apprend la réponse. */
    void answered(UUID recruiterId, CandidateView candidate, String clientName, Answer answer) {
        UserView member = users.byIds(List.of(recruiterId)).get(recruiterId);
        if (member == null || !member.active()) {
            return;
        }
        String language = member.locale() == null ? "fr" : member.locale();
        messaging.sendTemplate(Messaging.STAFF_SHARE_ANSWERED, new Messaging.Envelope(member.email(),
                member.fullName(), language, null, candidate.id(), Map.of(
                        "candidate.firstName", candidate.firstName(), "candidate.lastName", candidate.lastName(),
                        "client.name", clientName, "share.answer",
                        ANSWERS.get(answer).getOrDefault(language, ANSWERS.get(answer).get("fr")),
                        "recruiterUrl", urls.recruiter() + "/clients"), null));
    }

    private List<UserView> staff(Set<Role> roles) {
        return users.activeUsers().stream().filter(member -> roles.contains(member.role())).toList();
    }

    private static Messaging.Envelope envelope(UserView member, Map<String, String> variables) {
        return new Messaging.Envelope(member.email(), member.fullName(),
                member.locale() == null ? "fr" : member.locale(), null, null, variables, null);
    }

    private static String name(CandidateView candidate) {
        return (candidate.firstName() + " " + candidate.lastName()).strip();
    }
}

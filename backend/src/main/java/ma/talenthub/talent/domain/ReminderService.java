package ma.talenthub.talent.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Candidacy;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Relances datées à faire auprès d'un candidat (B6). */
@Service
@Transactional
public class ReminderService {

    public record ReminderView(UUID id, UUID candidateId, String candidateName, UUID applicationId, UUID offerId,
            String offerTitle, UUID assigneeId, String assigneeName, LocalDate dueOn, String note,
            String createdByName, boolean overdue, boolean done) {
    }

    private final ReminderRepository reminders;
    private final Candidates candidates;
    private final Applications applications;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final CompanyDirectory companies;
    private final Messaging messaging;
    private final UrlProperties urls;
    private final Clock clock;

    ReminderService(ReminderRepository reminders, Candidates candidates, Applications applications,
            OfferCatalog offers, UserDirectory users, CompanyDirectory companies, Messaging messaging,
            UrlProperties urls, Clock clock) {
        this.reminders = reminders;
        this.candidates = candidates;
        this.applications = applications;
        this.offers = offers;
        this.users = users;
        this.companies = companies;
        this.messaging = messaging;
        this.urls = urls;
        this.clock = clock;
    }

    /** Relances à faire, les plus anciennes d'abord : les siennes, ou toutes. */
    @Transactional(readOnly = true)
    public List<ReminderView> open(boolean mine, CurrentUser user) {
        return views(mine
                ? reminders.findTop100ByAssigneeIdAndDoneAtIsNullOrderByDueOnAsc(user.userId())
                : reminders.findTop100ByDoneAtIsNullOrderByDueOnAsc());
    }

    @Transactional(readOnly = true)
    public List<ReminderView> of(UUID candidateId) {
        requireCandidate(candidateId);
        return views(reminders.findByCandidateIdOrderByDueOnAsc(candidateId));
    }

    public ReminderView create(UUID candidateId, UUID applicationId, UUID assigneeId, LocalDate dueOn, String note,
            CurrentUser user) {
        requireCandidate(candidateId);
        if (applicationId != null && applications.history(candidateId).stream()
                .map(Candidacy::id)
                .noneMatch(applicationId::equals)) {
            throw ApiException.notFound("application.not_found", "Candidature introuvable");
        }
        if (dueOn.isBefore(today())) {
            throw ApiException.badRequest("reminder.past", "Choisissez une date à venir");
        }
        UUID assignee = assigneeId == null ? user.userId() : assigneeId;
        UserView member = users.byIds(List.of(assignee)).get(assignee);
        if (member == null || !member.active()
                || (member.role() != Role.COMPANY_ADMIN && member.role() != Role.RECRUITER)) {
            throw ApiException.badRequest("reminder.assignee", "Choisissez un recruteur ou un administrateur");
        }
        Reminder reminder = reminders.save(
                new Reminder(candidateId, applicationId, assignee, dueOn, note.strip(), user.userId()));
        return views(List.of(reminder)).getFirst();
    }

    public void done(UUID id, CurrentUser user) {
        require(id).done(user.userId(), clock.instant());
    }

    public void delete(UUID id) {
        reminders.delete(require(id));
    }

    /** Prévient les personnes chargées des relances du jour (une seule fois par relance). */
    public int notifyDue() {
        List<Reminder> due = reminders.findByDoneAtIsNullAndNotifiedAtIsNullAndDueOnLessThanEqual(today());
        Map<UUID, UserView> assignees = users.byIds(due.stream().map(Reminder::assigneeId).distinct().toList());
        Map<UUID, CandidateView> people = candidates.byIds(due.stream().map(Reminder::candidateId).toList());
        int sent = 0;
        for (Reminder reminder : due) {
            UserView assignee = assignees.get(reminder.assigneeId());
            CandidateView candidate = people.get(reminder.candidateId());
            if (assignee != null && assignee.active() && candidate != null && !candidate.anonymized()) {
                String locale = assignee.locale() == null ? "fr" : assignee.locale().substring(0, 2);
                messaging.sendTemplate(Messaging.STAFF_REMINDER, new Messaging.Envelope(assignee.email(),
                        assignee.fullName(), locale, null, candidate.id(),
                        Map.of("candidate.firstName", candidate.firstName(),
                                "candidate.lastName", candidate.lastName(),
                                "reminder.note", reminder.note(),
                                "recruiterUrl", urls.recruiter() + "/viviers/relances"),
                        null));
                sent++;
            }
            reminder.notified(clock.instant());
        }
        return sent;
    }

    private LocalDate today() {
        ZoneId zone = ZoneId.of(companies.get(TenantContext.require()).timezone());
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    private List<ReminderView> views(List<Reminder> list) {
        Map<UUID, CandidateView> people = candidates.byIds(list.stream().map(Reminder::candidateId).toList());
        Map<UUID, ApplicationRef> refs = applications
                .byIds(list.stream().map(Reminder::applicationId).filter(Objects::nonNull).toList())
                .stream()
                .collect(Collectors.toMap(ApplicationRef::id, Function.identity()));
        Map<UUID, OfferView> offered = offers.byIds(refs.values().stream().map(ApplicationRef::offerId).toList());
        Map<UUID, UserView> names = users.byIds(list.stream()
                .flatMap(r -> Stream.of(r.assigneeId(), r.createdBy()))
                .distinct()
                .toList());
        LocalDate today = today();
        return list.stream()
                .filter(r -> {
                    CandidateView person = people.get(r.candidateId());
                    return person != null && !person.anonymized();
                })
                .map(r -> {
                    CandidateView person = people.get(r.candidateId());
                    ApplicationRef ref = r.applicationId() == null ? null : refs.get(r.applicationId());
                    OfferView offer = ref == null ? null : offered.get(ref.offerId());
                    UserView assignee = names.get(r.assigneeId());
                    UserView author = names.get(r.createdBy());
                    return new ReminderView(r.getId(), r.candidateId(),
                            (person.firstName() + " " + person.lastName()).strip(),
                            ref == null ? null : ref.id(), offer == null ? null : offer.id(),
                            offer == null ? null : offer.title(), r.assigneeId(),
                            assignee == null ? null : assignee.fullName(), r.dueOn(), r.note(),
                            author == null ? null : author.fullName(),
                            r.doneAt() == null && r.dueOn().isBefore(today), r.doneAt() != null);
                })
                .toList();
    }

    private void requireCandidate(UUID candidateId) {
        if (!candidates.isSearchable(candidateId)) {
            throw ApiException.notFound("candidate.not_found", "Candidat introuvable");
        }
    }

    private Reminder require(UUID id) {
        return reminders.findById(id)
                .orElseThrow(() -> ApiException.notFound("reminder.not_found", "Relance introuvable"));
    }
}

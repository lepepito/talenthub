package ma.talenthub.hiring.domain;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.hiring.DecisionStatus;
import ma.talenthub.hiring.domain.Hiring.ConclusionInput;
import ma.talenthub.hiring.domain.Hiring.DecisionView;
import ma.talenthub.hiring.domain.Hiring.OpenInput;
import ma.talenthub.hiring.domain.Hiring.PendingVote;
import ma.talenthub.hiring.domain.Hiring.VoteInput;
import ma.talenthub.hiring.domain.Hiring.VoteView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Décision collégiale : chacun donne son avis sans voir ceux des autres, puis on conclut. */
@Service
@Transactional
public class DecisionService {

    private final HiringDecisionRepository decisions;
    private final DecisionVoteRepository votes;
    private final Applications applications;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final HiringNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;

    DecisionService(HiringDecisionRepository decisions, DecisionVoteRepository votes, Applications applications,
            Candidates candidates, OfferCatalog offers, UserDirectory users, HiringNotifier notifier,
            AuditTrail audit, Clock clock) {
        this.decisions = decisions;
        this.votes = votes;
        this.applications = applications;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
    }

    /** La décision en cours, ou la dernière prise. */
    @Transactional(readOnly = true)
    public Optional<DecisionView> latest(UUID applicationId, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        return decisions.findFirstByApplicationIdAndStatusNotOrderByCreatedAtDesc(applicationId,
                DecisionStatus.CANCELLED).map(decision -> view(decision, application, user));
    }

    public DecisionView open(UUID applicationId, OpenInput input, CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        if (application.status() != ApplicationStatus.ACTIVE) {
            throw ApiException.conflict("decision.application_closed", "La candidature n'est plus en cours");
        }
        if (decisions.existsByApplicationIdAndStatus(applicationId, DecisionStatus.OPEN)) {
            throw ApiException.conflict("decision.already_open", "Une décision est déjà en cours");
        }
        List<UUID> ids = input.participantIds().stream().distinct().toList();
        Map<UUID, UserView> people = users.byIds(ids);
        for (UUID id : ids) {
            UserView person = people.get(id);
            if (person == null || !person.active() || !applications.canSee(applicationId, as(person))) {
                throw ApiException.badRequest("decision.participant_no_access",
                        "Seules les personnes qui ont accès à la candidature peuvent donner leur avis");
            }
        }
        HiringDecision decision = decisions.saveAndFlush(
                new HiringDecision(applicationId, blankToNull(input.question()), user.userId()));
        ids.forEach(id -> votes.save(new DecisionVote(decision.getId(), id)));
        ids.stream().filter(id -> !id.equals(user.userId()))
                .forEach(id -> notifier.decisionRequested(application, people.get(id), user.userId()));
        applications.recordActivity(applicationId, Activity.DECISION_OPENED, user.userId(), Map.of());
        audit.record("decision.opened", "application", applicationId);
        return view(decision, application, user);
    }

    public DecisionView vote(UUID decisionId, VoteInput input, CurrentUser user) {
        HiringDecision decision = requireOpen(decisionId);
        ApplicationRef application = applications.requireVisible(decision.getApplicationId(), user);
        DecisionVote vote = votes.findByDecisionIdAndUserId(decisionId, user.userId())
                .orElseThrow(() -> ApiException.forbidden("decision.not_participant",
                        "Votre avis n'est pas demandé pour cette décision"));
        vote.cast(input.choice(), blankToNull(input.comment()), clock.instant());
        audit.record("decision.voted", "application", decision.getApplicationId());
        return view(decision, application, user);
    }

    public DecisionView conclude(UUID decisionId, ConclusionInput input, CurrentUser user) {
        HiringDecision decision = requireOpen(decisionId);
        ApplicationRef application = applications.requireVisible(decision.getApplicationId(), user);
        if (!canConclude(application, user)) {
            throw ApiException.forbidden("decision.not_allowed",
                    "La conclusion revient au recruteur ou au responsable");
        }
        decision.conclude(input.outcome(), blankToNull(input.conclusion()), user.userId(), clock.instant());
        applications.recordActivity(application.id(), Activity.DECISION_CONCLUDED, user.userId(),
                Map.of("outcome", input.outcome().name()));
        audit.record("decision.concluded", "application", application.id(), Map.of("outcome", input.outcome().name()));
        return view(decision, application, user);
    }

    public void cancel(UUID decisionId, CurrentUser user) {
        HiringDecision decision = requireOpen(decisionId);
        applications.requireVisible(decision.getApplicationId(), user);
        decision.cancel();
        audit.record("decision.cancelled", "application", decision.getApplicationId());
    }

    /** Les décisions qui attendent mon avis. */
    @Transactional(readOnly = true)
    public List<PendingVote> waitingFor(CurrentUser user) {
        Map<UUID, HiringDecision> open = decisions
                .findAllById(votes.findByUserIdAndChoiceIsNull(user.userId()).stream()
                        .map(DecisionVote::getDecisionId).toList())
                .stream()
                .filter(d -> d.getStatus() == DecisionStatus.OPEN)
                .collect(java.util.stream.Collectors.toMap(HiringDecision::getId, d -> d));
        List<ApplicationRef> visible = applications
                .byIds(open.values().stream().map(HiringDecision::getApplicationId).toList())
                .stream()
                .filter(a -> a.status() == ApplicationStatus.ACTIVE && applications.canSee(a.id(), user))
                .toList();
        Map<UUID, CandidateView> people = candidates.byIds(visible.stream().map(ApplicationRef::candidateId).toList());
        Map<UUID, OfferView> titles = offers.byIds(visible.stream().map(ApplicationRef::offerId).toList());
        Map<UUID, UserView> openers = users.byIds(open.values().stream().map(HiringDecision::getOpenedBy).toList());
        return visible.stream()
                .flatMap(a -> open.values().stream().filter(d -> d.getApplicationId().equals(a.id())).map(d -> {
                    CandidateView candidate = people.get(a.candidateId());
                    UserView opener = openers.get(d.getOpenedBy());
                    return new PendingVote(d.getId(), a.id(), a.offerId(), titles.get(a.offerId()).title(),
                            candidate.firstName() + " " + candidate.lastName(),
                            opener == null ? "" : opener.fullName(), d.getCreatedAt());
                }))
                .sorted((a, b) -> a.openedAt().compareTo(b.openedAt()))
                .toList();
    }

    private DecisionView view(HiringDecision decision, ApplicationRef application, CurrentUser user) {
        List<DecisionVote> list = votes.findByDecisionIdOrderByCreatedAt(decision.getId());
        Map<UUID, UserView> people = users.byIds(Stream.concat(list.stream().map(DecisionVote::getUserId),
                Stream.of(decision.getOpenedBy(), decision.getDecidedBy()).filter(Objects::nonNull)).toList());
        boolean open = decision.getStatus() == DecisionStatus.OPEN;
        Optional<DecisionVote> mine = list.stream().filter(v -> v.getUserId().equals(user.userId())).findFirst();
        boolean hidden = open && mine.isPresent() && mine.get().getChoice() == null;
        List<VoteView> views = list.stream().map(v -> {
            boolean shown = !hidden || v.getUserId().equals(user.userId());
            return new VoteView(v.getUserId(), name(people, v.getUserId()), v.getChoice() != null,
                    shown ? v.getChoice() : null, shown ? v.getComment() : null, v.getVotedAt());
        }).toList();
        return new DecisionView(decision.getId(), decision.getApplicationId(), decision.getStatus(),
                decision.getQuestion(), name(people, decision.getOpenedBy()), decision.getCreatedAt(),
                decision.getOutcome(), decision.getConclusion(), name(people, decision.getDecidedBy()),
                decision.getDecidedAt(), views, open && mine.isPresent(),
                open && canConclude(application, user), hidden);
    }

    /** Le recruteur, l'administrateur, ou le responsable du recrutement de l'offre. */
    private boolean canConclude(ApplicationRef application, CurrentUser user) {
        return user.role() == Role.COMPANY_ADMIN || user.role() == Role.RECRUITER
                || user.userId().equals(offers.get(application.offerId()).managerId());
    }

    private HiringDecision requireOpen(UUID id) {
        HiringDecision decision = decisions.findById(id)
                .orElseThrow(() -> ApiException.notFound("decision.not_found", "Décision introuvable"));
        if (decision.getStatus() != DecisionStatus.OPEN) {
            throw ApiException.conflict("decision.closed", "Cette décision est déjà close");
        }
        return decision;
    }

    private static CurrentUser as(UserView person) {
        return new CurrentUser(person.id(), TenantContext.require(), person.role(), person.fullName(), false);
    }

    private static String name(Map<UUID, UserView> people, UUID id) {
        UserView person = id == null ? null : people.get(id);
        return person == null ? null : person.fullName();
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

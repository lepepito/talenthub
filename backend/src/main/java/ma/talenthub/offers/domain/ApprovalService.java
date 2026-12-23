package ma.talenthub.offers.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.ApprovalStatus;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.domain.Approvals.ApprovalView;
import ma.talenthub.offers.domain.Approvals.Detail;
import ma.talenthub.offers.domain.Approvals.OfferState;
import ma.talenthub.offers.domain.Approvals.Pending;
import ma.talenthub.offers.domain.Approvals.RequestInput;
import ma.talenthub.offers.domain.Approvals.Rule;
import ma.talenthub.offers.domain.Approvals.RuleInput;
import ma.talenthub.offers.domain.Approvals.StepView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Circuit de validation des offres avant publication (A2). */
@Service
@Transactional
public class ApprovalService {

    private final ApprovalRuleRepository rules;
    private final OfferApprovalRepository approvals;
    private final OfferRepository offers;
    private final UserDirectory users;
    private final ApprovalNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;

    ApprovalService(ApprovalRuleRepository rules, OfferApprovalRepository approvals, OfferRepository offers,
            UserDirectory users, ApprovalNotifier notifier, AuditTrail audit, Clock clock) {
        this.rules = rules;
        this.approvals = approvals;
        this.offers = offers;
        this.users = users;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Rule> rules() {
        List<ApprovalRule> steps = rules.findAllByOrderByPosition();
        Map<UUID, UserView> people = users.byIds(steps.stream().map(ApprovalRule::getApproverId).toList());
        return steps.stream().map(step -> {
            UserView person = people.get(step.getApproverId());
            return new Rule(step.getName(), step.getApproverId(), person == null ? "" : person.fullName(),
                    person != null && person.active());
        }).toList();
    }

    /** Remplace tout le circuit. Une liste vide rend la publication directe. */
    public List<Rule> saveRules(List<RuleInput> input) {
        Map<UUID, UserView> people = users.byIds(input.stream().map(RuleInput::approverId).toList());
        for (RuleInput step : input) {
            UserView person = people.get(step.approverId());
            if (person == null || !person.active()) {
                throw ApiException.badRequest("offer.unknown_member", "Personne introuvable dans l'équipe");
            }
        }
        rules.deleteAll(rules.findAllByOrderByPosition());
        List<ApprovalRule> steps = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            steps.add(new ApprovalRule(i, input.get(i).name().strip(), input.get(i).approverId()));
        }
        rules.saveAllAndFlush(steps);
        audit.record("offer.approval_rules_updated", "company", TenantContext.require(),
                Map.of("steps", steps.size()));
        return rules();
    }

    @Transactional(readOnly = true)
    OfferState state(OfferView offer, CurrentUser user) {
        OfferApproval latest = latest(offer.id());
        boolean required = rules.count() > 0;
        boolean approved = latest != null && latest.getStatus() == ApprovalStatus.APPROVED;
        boolean current = approved && latest.getFingerprint().equals(fingerprint(offer));
        return new OfferState(required, !required || current, approved && !current,
                latest == null ? null : view(latest, user));
    }

    ApprovalView request(OfferView offer, RequestInput input, CurrentUser user) {
        List<ApprovalRule> steps = rules.findAllByOrderByPosition();
        if (steps.isEmpty()) {
            throw ApiException.conflict("offer.approval_not_needed", "Aucune validation n'est demandée");
        }
        OfferApproval latest = latest(offer.id());
        if (latest != null && latest.getStatus() == ApprovalStatus.PENDING) {
            throw ApiException.conflict("offer.approval_pending", "Une demande est déjà en cours");
        }
        Map<UUID, UserView> people = users.byIds(steps.stream().map(ApprovalRule::getApproverId).toList());
        if (steps.stream().anyMatch(s -> !isActive(people.get(s.getApproverId())))) {
            throw ApiException.conflict("offer.approver_inactive",
                    "Une personne du circuit n'a plus accès : le circuit est à mettre à jour");
        }
        OfferApproval approval = new OfferApproval(offer.id(), user.userId(), blankToNull(input.note()),
                input.budget(), offer.salaryCurrency(), fingerprint(offer),
                steps.stream().map(s -> ApprovalStep.waiting(s.getName(), s.getApproverId())).toList());
        approvals.saveAndFlush(approval);
        audit.record("offer.approval_requested", "offer", offer.id());
        notifier.requested(approval, offer, user.userId());
        return view(approval, user);
    }

    void cancel(UUID offerId) {
        OfferApproval latest = latest(offerId);
        if (latest == null || latest.getStatus() != ApprovalStatus.PENDING) {
            throw ApiException.conflict("approval.not_pending", "Aucune demande en cours");
        }
        latest.cancel(false, clock.instant());
        approvals.flush();
        audit.record("offer.approval_cancelled", "offer", offerId);
    }

    /** La publication exige une validation accordée pour le contenu actuel. */
    @Transactional(readOnly = true)
    void requireApproval(OfferView offer) {
        if (rules.count() == 0) {
            return;
        }
        OfferApproval latest = latest(offer.id());
        if (latest == null || latest.getStatus() != ApprovalStatus.APPROVED
                || !latest.getFingerprint().equals(fingerprint(offer))) {
            throw ApiException.conflict("offer.approval_required",
                    "L'offre doit être validée avant d'être publiée");
        }
    }

    /**
     * Un changement du poste (intitulé, contrat, rémunération) annule la demande en cours ; sur une
     * offre publiée et validée, il est refusé.
     */
    void offerEdited(OfferView before, OfferView after) {
        if (fingerprint(before).equals(fingerprint(after))) {
            return;
        }
        OfferApproval latest = latest(after.id());
        if (latest == null) {
            return;
        }
        if (latest.getStatus() == ApprovalStatus.PENDING) {
            latest.cancel(true, clock.instant());
            audit.record("offer.approval_cancelled", "offer", after.id(), Map.of("reason", "offer_changed"));
        } else if (after.status() == OfferStatus.PUBLISHED && latest.getStatus() == ApprovalStatus.APPROVED
                && latest.getFingerprint().equals(fingerprint(before)) && rules.count() > 0) {
            throw ApiException.conflict("offer.approval_locked",
                    "Intitulé, contrat et rémunération sont validés : clôturez l'offre pour les modifier");
        }
    }

    /** Les demandes qui attendent ma décision. */
    @Transactional(readOnly = true)
    public List<Pending> waitingFor(CurrentUser user) {
        List<OfferApproval> waiting = approvals.findByStatusAndCurrentApproverIdOrderByCreatedAt(
                ApprovalStatus.PENDING, user.userId());
        Map<UUID, Offer> byId = offers.findAllById(waiting.stream().map(OfferApproval::getOfferId).toList())
                .stream().collect(Collectors.toMap(Offer::getId, o -> o));
        Map<UUID, UserView> people = users.byIds(waiting.stream().map(OfferApproval::getRequestedBy).toList());
        return waiting.stream()
                .map(a -> new Pending(a.getId(), a.getOfferId(), byId.get(a.getOfferId()).toView().title(),
                        a.getSteps().get(a.currentStep().orElseThrow()).name(),
                        name(people, a.getRequestedBy()), a.getCreatedAt()))
                .toList();
    }

    /** Visible par les recruteurs, les administrateurs et les personnes du circuit de la demande. */
    @Transactional(readOnly = true)
    public Detail detail(UUID id, CurrentUser user) {
        OfferApproval approval = require(id, user);
        OfferView offer = offers.findById(approval.getOfferId()).orElseThrow().toView();
        Map<UUID, UserView> people = users.byIds(Stream.of(offer.recruiterId(), offer.managerId())
                .filter(Objects::nonNull).toList());
        return new Detail(view(approval, user), Approvals.summary(offer, name(people, offer.recruiterId()),
                name(people, offer.managerId())));
    }

    public ApprovalView decide(UUID id, boolean approve, String comment, CurrentUser user) {
        OfferApproval approval = require(id, user);
        if (approval.getStatus() != ApprovalStatus.PENDING) {
            throw ApiException.conflict("approval.not_pending", "Cette demande est déjà traitée ou annulée");
        }
        if (!user.userId().equals(approval.getCurrentApproverId())) {
            throw ApiException.forbidden("approval.not_yours", "La décision revient à une autre personne");
        }
        String note = blankToNull(comment);
        if (!approve && note == null) {
            throw ApiException.badRequest("approval.comment_required", "Expliquez le refus");
        }
        String step = approval.getSteps().get(approval.currentStep().orElseThrow()).name();
        boolean finished = approval.decide(approve, note, clock.instant());
        approvals.saveAndFlush(approval);
        audit.record(approve ? "offer.approval_approved" : "offer.approval_rejected", "offer", approval.getOfferId(),
                Map.of("step", step));
        OfferView offer = offers.findById(approval.getOfferId()).orElseThrow().toView();
        if (finished) {
            notifier.decided(approval, offer, user.userId());
        } else {
            notifier.requested(approval, offer, approval.getRequestedBy());
        }
        return view(approval, user);
    }

    private ApprovalView view(OfferApproval approval, CurrentUser user) {
        Set<UUID> ids = new HashSet<>();
        ids.add(approval.getRequestedBy());
        approval.getSteps().forEach(s -> ids.add(s.approverId()));
        Map<UUID, UserView> people = users.byIds(ids);
        List<StepView> steps = approval.getSteps().stream()
                .map(s -> new StepView(s.name(), s.approverId(), name(people, s.approverId()), s.decision(),
                        s.comment(), s.decidedAt()))
                .toList();
        return new ApprovalView(approval.getId(), approval.getOfferId(), approval.getStatus(),
                approval.getRequestedBy(), name(people, approval.getRequestedBy()), approval.getCreatedAt(),
                approval.getNote(), approval.getBudget(), approval.getCurrency(), steps,
                approval.currentStep().isPresent() ? approval.currentStep().getAsInt() : null,
                approval.getDecidedAt(), approval.isOfferChanged(),
                user.userId().equals(approval.getCurrentApproverId()));
    }

    private OfferApproval require(UUID id, CurrentUser user) {
        return approvals.findById(id)
                .filter(a -> user.role() == Role.COMPANY_ADMIN || user.role() == Role.RECRUITER
                        || a.getSteps().stream().anyMatch(s -> s.approverId().equals(user.userId())))
                .orElseThrow(() -> ApiException.notFound("approval.not_found", "Demande introuvable"));
    }

    private OfferApproval latest(UUID offerId) {
        return approvals.findFirstByOfferIdOrderByCreatedAtDescIdDesc(offerId).orElse(null);
    }

    /** Ce que la validation porte : un changement d'un de ces champs la rend caduque. */
    static String fingerprint(OfferView offer) {
        String material = String.join("\u001f", offer.title(), String.valueOf(offer.contractType()),
                String.valueOf(offer.durationMonths()), String.valueOf(offer.salaryMin()),
                String.valueOf(offer.salaryMax()), offer.salaryCurrency(), String.valueOf(offer.salaryPeriod()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean isActive(UserView person) {
        return person != null && person.active();
    }

    private static String name(Map<UUID, UserView> people, UUID id) {
        UserView person = id == null ? null : people.get(id);
        return person == null ? null : person.fullName();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

package ma.talenthub.evaluations.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.StageRef;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.evaluations.Recommendation;
import ma.talenthub.evaluations.domain.EvaluationViews.ApplicationEvaluations;
import ma.talenthub.evaluations.domain.EvaluationViews.Evaluator;
import ma.talenthub.evaluations.domain.EvaluationViews.Pending;
import ma.talenthub.evaluations.domain.EvaluationViews.Sheet;
import ma.talenthub.evaluations.domain.EvaluationViews.StageEvaluations;
import ma.talenthub.evaluations.domain.EvaluationViews.Summary;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.interviews.InterviewPanels;
import ma.talenthub.interviews.InterviewPanels.Seat;
import ma.talenthub.interviews.InterviewStatus;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Évaluations indépendantes (D4). Règle de gestion du cahier des charges : « les évaluations d'une
 * étape ne sont visibles des autres évaluateurs qu'une fois la leur soumise ». Qui n'est pas attendu
 * peut consulter les avis, mais ne peut alors plus donner le sien pour cette étape.
 */
@Service
@Transactional
public class EvaluationService {

    public record RatingInput(UUID criterionId, Integer score, String note) {
    }

    public record Input(List<RatingInput> ratings, String comment, Recommendation recommendation) {
    }

    private final EvaluationRepository evaluations;
    private final EvaluationAccessRepository access;
    private final ScorecardService scorecards;
    private final Applications applications;
    private final InterviewPanels panels;
    private final Candidates candidates;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final Messaging messaging;
    private final AuditTrail audit;
    private final UrlProperties urls;
    private final Clock clock;

    EvaluationService(EvaluationRepository evaluations, EvaluationAccessRepository access,
            ScorecardService scorecards, Applications applications, InterviewPanels panels, Candidates candidates,
            OfferCatalog offers, UserDirectory users, Messaging messaging, AuditTrail audit, UrlProperties urls,
            Clock clock) {
        this.evaluations = evaluations;
        this.access = access;
        this.scorecards = scorecards;
        this.applications = applications;
        this.panels = panels;
        this.candidates = candidates;
        this.offers = offers;
        this.users = users;
        this.messaging = messaging;
        this.audit = audit;
        this.urls = urls;
        this.clock = clock;
    }

    /** Tout ce qu'une personne peut savoir des évaluations d'une candidature. */
    private record Context(ApplicationRef application, boolean insider, List<Seat> seats,
            List<EvaluationAccess> accesses, List<Evaluation> sheets) {

        /** Les personnes attendues à une étape : intervenants, personnes sollicitées, auteurs. */
        Set<UUID> expected(UUID stageId) {
            return Stream.of(
                    seats.stream().filter(s -> stageId.equals(s.stageId())).map(Seat::userId),
                    accesses.stream().filter(a -> a.stageId().equals(stageId) && a.requested())
                            .map(EvaluationAccess::userId),
                    sheets.stream().filter(e -> e.stageId().equals(stageId)).map(Evaluation::evaluatorId))
                    .flatMap(Function.identity())
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        }

        Optional<Evaluation> sheet(UUID stageId, UUID userId) {
            return sheets.stream()
                    .filter(e -> e.stageId().equals(stageId) && e.evaluatorId().equals(userId))
                    .findFirst();
        }

        boolean revealed(UUID stageId, UUID userId) {
            return accesses.stream()
                    .anyMatch(a -> a.stageId().equals(stageId) && a.userId().equals(userId) && a.revealed());
        }
    }

    @Transactional(readOnly = true)
    public ApplicationEvaluations of(UUID applicationId, CurrentUser user) {
        Context context = open(applicationId, user);
        ApplicationRef application = context.application();
        List<StageRef> pipeline = applications.stages(application.offerId());

        // Une étape retirée du pipeline garde ses évaluations, sous le nom qu'elle portait.
        Map<UUID, String> names = new LinkedHashMap<>();
        pipeline.forEach(s -> names.put(s.id(), s.name()));
        context.sheets().forEach(e -> names.putIfAbsent(e.stageId(), e.stageName()));

        List<UUID> stageIds = names.keySet().stream()
                .filter(id -> context.insider() || context.expected(id).contains(user.userId()))
                .toList();
        Map<UUID, ScorecardService.Grid> grids = scorecards.grids(stageIds);
        Map<UUID, UserView> people = users.byIds(stageIds.stream()
                .flatMap(id -> context.expected(id).stream())
                .distinct()
                .toList());
        boolean writable = writable(application);
        CandidateView candidate = candidates.get(application.candidateId());

        return new ApplicationEvaluations(candidate.firstName(), candidate.lastName(),
                offers.get(application.offerId()).title(),
                stageIds.stream()
                        .map(id -> stage(context, id, names.get(id), grids.get(id), people, writable, user))
                        .toList());
    }

    private StageEvaluations stage(Context context, UUID stageId, String name, ScorecardService.Grid grid,
            Map<UUID, UserView> people, boolean writable, CurrentUser user) {
        UUID me = user.userId();
        Set<UUID> expected = context.expected(stageId);
        Optional<Evaluation> mine = context.sheet(stageId, me);
        boolean submitted = mine.map(Evaluation::submitted).orElse(false);
        boolean revealed = context.revealed(stageId, me);
        boolean visible = submitted || revealed;
        List<Evaluation> sent = context.sheets().stream()
                .filter(e -> e.stageId().equals(stageId) && e.submitted())
                .toList();

        List<Evaluator> evaluators = expected.stream()
                .filter(people::containsKey)
                .map(id -> new Evaluator(id, people.get(id).fullName(),
                        context.sheet(stageId, id).map(Evaluation::submitted).orElse(false),
                        context.accesses().stream().anyMatch(a -> a.stageId().equals(stageId)
                                && a.userId().equals(id) && a.requested()),
                        context.seats().stream().anyMatch(s -> stageId.equals(s.stageId()) && s.userId().equals(id))))
                .toList();
        boolean current = stageId.equals(context.application().stageId());

        return new StageEvaluations(stageId, name, current, grid.criteria(), grid.configured(),
                mine.map(e -> sheet(e, people)).orElse(null),
                evaluators,
                visible ? sent.stream().filter(e -> !e.evaluatorId().equals(me)).map(e -> sheet(e, people)).toList()
                        : null,
                visible ? summary(sent) : null,
                writable && !submitted && !revealed,
                writable && context.insider() && !visible && mine.isEmpty() && !expected.contains(me)
                        && !sent.isEmpty(),
                revealed);
    }

    private static Sheet sheet(Evaluation e, Map<UUID, UserView> people) {
        UserView author = people.get(e.evaluatorId());
        return new Sheet(e.evaluatorId(), author == null ? null : author.fullName(), e.ratings(), e.comment(),
                e.recommendation(), e.score(), e.submittedAt(), e.updatedAt());
    }

    private static Summary summary(List<Evaluation> sent) {
        if (sent.isEmpty()) {
            return new Summary(0, null, Map.of());
        }
        double[] scores = sent.stream().map(Evaluation::score).filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue).toArray();
        Double average = scores.length == 0 ? null
                : Math.round(java.util.Arrays.stream(scores).average().orElse(0) * 10) / 10.0;
        Map<Recommendation, Long> counts = new EnumMap<>(Recommendation.class);
        sent.forEach(e -> counts.merge(e.recommendation(), 1L, Long::sum));
        return new Summary(sent.size(), average, counts);
    }

    /** Enregistre mon brouillon, ou l'envoie : il ne pourra plus être modifié. */
    public void save(UUID applicationId, UUID stageId, Input input, boolean submit, CurrentUser user) {
        Context context = open(applicationId, user);
        requireWritable(context.application());
        StageRef stage = requireStage(context, stageId, user);
        if (context.revealed(stageId, user.userId())) {
            throw ApiException.conflict("evaluation.revealed",
                    "Vous avez consulté les avis des autres : vous ne pouvez plus donner le vôtre à cette étape");
        }
        Evaluation evaluation = context.sheet(stageId, user.userId())
                .orElseGet(() -> new Evaluation(applicationId, stageId, user.userId()));
        if (evaluation.submitted()) {
            throw ApiException.conflict("evaluation.already_submitted", "Votre évaluation est déjà envoyée");
        }

        Map<UUID, RatingInput> given = input.ratings().stream()
                .collect(Collectors.toMap(RatingInput::criterionId, Function.identity(), (a, b) -> b));
        List<Rating> ratings = scorecards.grids(List.of(stageId)).get(stageId).criteria().stream()
                .map(c -> {
                    RatingInput r = given.get(c.id());
                    return new Rating(c.id(), c.label(), c.weight(), r == null ? null : r.score(),
                            r == null ? null : blankToNull(r.note()));
                })
                .toList();
        Instant now = clock.instant();
        evaluation.write(stage.name(), ratings, blankToNull(input.comment()), input.recommendation(), now);
        if (submit) {
            if (evaluation.score() == null || input.recommendation() == null) {
                throw ApiException.badRequest("evaluation.incomplete",
                        "Notez au moins un critère et donnez votre avis global");
            }
            evaluation.submit(now);
        }
        evaluations.save(evaluation);
        if (submit) {
            applications.recordActivity(applicationId, Activity.EVALUATION_SUBMITTED, user.userId(),
                    Map.of("stage", stage.name()));
            audit.record("evaluation.submitted", "application", applicationId, Map.of("stage", stage.name()));
        }
    }

    /** Voir les avis des autres sans donner le sien. */
    public void reveal(UUID applicationId, UUID stageId, CurrentUser user) {
        Context context = open(applicationId, user);
        StageRef stage = requireStage(context, stageId, user);
        if (!context.insider() || context.expected(stageId).contains(user.userId())) {
            throw ApiException.conflict("evaluation.must_submit_first",
                    "Envoyez d'abord votre évaluation : les autres restent masquées jusque-là");
        }
        EvaluationAccess mine = accessOf(applicationId, stageId, user.userId());
        mine.reveal(clock.instant());
        access.save(mine);
        audit.record("evaluation.revealed", "application", applicationId, Map.of("stage", stage.name()));
    }

    /** Demande l'avis de membres de l'équipe, qui reçoivent un e-mail avec le lien pour évaluer. */
    public void request(UUID applicationId, UUID stageId, List<UUID> userIds, CurrentUser user) {
        Context context = open(applicationId, user);
        requireWritable(context.application());
        StageRef stage = requireStage(context, stageId, user);
        Map<UUID, UserView> team = users.activeUsers().stream()
                .collect(Collectors.toMap(UserView::id, Function.identity()));
        Instant now = clock.instant();
        List<String> asked = new ArrayList<>();
        for (UUID id : new LinkedHashSet<>(userIds)) {
            UserView member = team.get(id);
            if (member == null) {
                throw ApiException.badRequest("evaluation.unknown_user", "Ce compte n'est pas actif");
            }
            if (context.revealed(stageId, id)) {
                throw ApiException.conflict("evaluation.already_revealed",
                        member.fullName() + " a déjà consulté les avis de cette étape");
            }
            if (context.sheet(stageId, id).map(Evaluation::submitted).orElse(false)) {
                continue;
            }
            EvaluationAccess theirs = accessOf(applicationId, stageId, id);
            theirs.request(user.userId(), now);
            access.save(theirs);
            asked.add(id.toString());
            if (!id.equals(user.userId())) {
                notify(context.application(), stage, member, user);
            }
        }
        if (!asked.isEmpty()) {
            audit.record("evaluation.requested", "application", applicationId,
                    Map.of("stage", stage.name(), "users", asked));
        }
    }

    /** Ce que j'ai à évaluer : demandes, entretiens passés et brouillons pas encore envoyés. */
    @Transactional(readOnly = true)
    public List<Pending> pending(CurrentUser user) {
        UUID me = user.userId();
        Instant now = clock.instant();
        record Key(UUID applicationId, UUID stageId) {
        }
        record Due(Instant interviewAt, UUID requestedBy, boolean draft) {
            Due merge(Due other) {
                return new Due(interviewAt != null ? interviewAt : other.interviewAt,
                        requestedBy != null ? requestedBy : other.requestedBy, draft || other.draft);
            }
        }
        Map<Key, Due> due = new LinkedHashMap<>();
        panels.ofUser(me).stream()
                .filter(s -> s.stageId() != null && s.status() == InterviewStatus.CONFIRMED
                        && !s.startsAt().isAfter(now))
                .forEach(s -> due.merge(new Key(s.applicationId(), s.stageId()), new Due(s.startsAt(), null, false),
                        Due::merge));
        List<EvaluationAccess> mine = access.findByUserId(me);
        mine.stream().filter(EvaluationAccess::requested)
                .forEach(a -> due.merge(new Key(a.applicationId(), a.stageId()), new Due(null, a.requestedBy(), false),
                        Due::merge));
        List<Evaluation> written = evaluations.findByEvaluatorId(me);
        written.stream().filter(e -> !e.submitted())
                .forEach(e -> due.merge(new Key(e.applicationId(), e.stageId()), new Due(null, null, true),
                        Due::merge));
        written.stream().filter(Evaluation::submitted)
                .forEach(e -> due.remove(new Key(e.applicationId(), e.stageId())));
        mine.stream().filter(EvaluationAccess::revealed)
                .forEach(a -> due.remove(new Key(a.applicationId(), a.stageId())));

        Map<UUID, ApplicationRef> open = applications.byIds(due.keySet().stream().map(Key::applicationId).toList())
                .stream()
                .filter(a -> a.status() == ApplicationStatus.ACTIVE)
                .collect(Collectors.toMap(ApplicationRef::id, Function.identity()));
        Map<UUID, OfferView> byOffer = offers.byIds(open.values().stream().map(ApplicationRef::offerId).distinct()
                .toList());
        Map<UUID, Map<UUID, String>> stageNames = byOffer.keySet().stream().collect(Collectors.toMap(
                Function.identity(), offerId -> applications.stages(offerId).stream()
                        .collect(Collectors.toMap(StageRef::id, StageRef::name))));
        Map<UUID, CandidateView> people = candidates.byIds(open.values().stream().map(ApplicationRef::candidateId)
                .toList());
        Map<UUID, UserView> requesters = users.byIds(due.values().stream().map(Due::requestedBy)
                .filter(Objects::nonNull).distinct().toList());

        return due.entrySet().stream()
                .filter(e -> open.containsKey(e.getKey().applicationId()))
                .map(e -> {
                    ApplicationRef application = open.get(e.getKey().applicationId());
                    String stageName = stageNames.get(application.offerId()).get(e.getKey().stageId());
                    if (stageName == null) {
                        return null;
                    }
                    CandidateView candidate = people.get(application.candidateId());
                    UserView requester = e.getValue().requestedBy() == null ? null
                            : requesters.get(e.getValue().requestedBy());
                    return new Pending(application.id(), e.getKey().stageId(), stageName, candidate.firstName(),
                            candidate.lastName(), application.offerId(),
                            byOffer.get(application.offerId()).title(), e.getValue().interviewAt(),
                            requester == null ? null : requester.fullName(), e.getValue().draft(),
                            applications.canSee(application.id(), user));
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(Pending::interviewAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    private Context open(UUID applicationId, CurrentUser user) {
        ApplicationRef application = applications.find(applicationId).orElseThrow(EvaluationService::notFound);
        boolean insider = applications.canSee(applicationId, user);
        List<Seat> seats = panels.ofApplication(applicationId);
        List<EvaluationAccess> accesses = access.findByApplicationId(applicationId);
        // Un intervenant ou une personne sollicitée évalue même sans accès au reste de la candidature.
        if (!insider && seats.stream().noneMatch(s -> s.userId().equals(user.userId()))
                && accesses.stream().noneMatch(a -> a.userId().equals(user.userId()) && a.requested())) {
            throw notFound();
        }
        return new Context(application, insider, seats, accesses, evaluations.findByApplicationId(applicationId));
    }

    private StageRef requireStage(Context context, UUID stageId, CurrentUser user) {
        if (!context.insider() && !context.expected(stageId).contains(user.userId())) {
            throw ApiException.notFound("stage.not_found", "Étape introuvable");
        }
        return applications.stages(context.application().offerId()).stream()
                .filter(s -> s.id().equals(stageId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("stage.not_found", "Étape introuvable"));
    }

    private boolean writable(ApplicationRef application) {
        return application.status() != ApplicationStatus.MERGED
                && !candidates.get(application.candidateId()).anonymized();
    }

    private void requireWritable(ApplicationRef application) {
        if (!writable(application)) {
            throw ApiException.conflict("application.closed", "Cette candidature ne reçoit plus d'évaluations");
        }
    }

    private EvaluationAccess accessOf(UUID applicationId, UUID stageId, UUID userId) {
        return access.findByApplicationIdAndStageIdAndUserId(applicationId, stageId, userId)
                .orElseGet(() -> new EvaluationAccess(applicationId, stageId, userId));
    }

    private void notify(ApplicationRef application, StageRef stage, UserView member, CurrentUser sender) {
        CandidateView candidate = candidates.get(application.candidateId());
        OfferView offer = offers.get(application.offerId());
        String language = member.locale() != null && member.locale().startsWith("ar") ? "ar"
                : member.locale() != null && member.locale().startsWith("en") ? "en" : "fr";
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("candidate.firstName", candidate.firstName());
        variables.put("candidate.lastName", candidate.lastName());
        variables.put("offer.title", offer.translations().containsKey(language)
                ? offer.translations().get(language).title() : offer.title());
        variables.put("stage.name", stage.name());
        variables.put("recruiterUrl", urls.recruiter() + "/avis?candidature=" + application.id() + "&etape="
                + stage.id());
        // Lié au candidat, pour disparaître avec ses données, mais pas à l'historique de la candidature.
        messaging.sendTemplate(Messaging.STAFF_EVALUATION_REQUESTED, new Messaging.Envelope(member.email(),
                member.fullName(), language, null, candidate.id(), variables, sender.userId()));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static ApiException notFound() {
        return ApiException.notFound("application.not_found", "Candidature introuvable");
    }
}

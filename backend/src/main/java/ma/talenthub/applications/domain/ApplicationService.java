package ma.talenthub.applications.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.offers.QuestionType;
import ma.talenthub.applications.StageRef;
import ma.talenthub.applications.Activity;
import ma.talenthub.applications.ApplicationClosed;
import ma.talenthub.applications.ApplicationReceived;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Candidacy;
import ma.talenthub.applications.CandidateApplication;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.StageKind;
import ma.talenthub.applications.TestStageEntered;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.AutoAdvance;
import ma.talenthub.applications.Applications;
import ma.talenthub.applications.Availability;
import ma.talenthub.applications.KnockoutStatus;
import ma.talenthub.applications.RejectionReason;
import ma.talenthub.applications.UnmetCriterion;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentKind;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.compliance.ConsentView;
import ma.talenthub.compliance.Consents;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Traitement des candidatures par les recruteurs. */
@Service
@Transactional
public class ApplicationService implements Applications {

    public record Card(UUID id, UUID candidateId, String firstName, String lastName, String email, String city,
            UUID stageId, ApplicationStatus status, ApplicationSource source, KnockoutStatus knockoutStatus,
            RejectionReason rejectionReason, Instant appliedAt, Instant stageChangedAt, Integer score,
            Availability availability, boolean possibleDuplicate, boolean newMessage) {
    }

    /** @param anonymized candidatures dont les données ont été effacées, absentes du tableau */
    public record Board(UUID offerId, String offerTitle, OfferStatus offerStatus,
            List<PipelineService.StageView> stages, List<Card> applications, int anonymized) {
    }

    public record EventView(UUID id, ApplicationEvent.Type type, String actorName, Map<String, String> details,
            Instant at) {
    }

    public record OtherApplication(UUID id, UUID offerId, String offerTitle, ApplicationStatus status,
            Instant appliedAt) {
    }

    public record Detail(UUID id, UUID offerId, String offerTitle, UUID stageId,
            List<PipelineService.StageView> stages, ApplicationStatus status, ApplicationSource source,
            String sourceDetail, String locale, Instant appliedAt, Instant updatedAt, KnockoutStatus knockoutStatus,
            List<KnockoutReason> knockoutReasons, RejectionReason rejectionReason, String rejectionComment,
            String coverLetter, List<Answer> answers, CandidateView candidate, UUID cvDocumentId,
            List<DocumentView> documents, List<EventView> events, List<MessageView> messages,
            List<ConsentView> consents, List<OtherApplication> otherApplications, Integer score,
            Integer expectedSalary, Availability availability, List<CandidateView> mergedProfiles, UUID mergedInto) {
    }

    /** Résultat d'une action groupée : les candidatures déjà closes sont laissées telles quelles. */
    public record ActionResult(int updated, int skipped) {
    }

    public record OfferCounts(UUID offerId, long total, long active, long hired) {
    }

    public record ManualApplication(CandidateContact candidate, ApplicationSource source, String sourceDetail,
            boolean sendEmail, Integer expectedSalary, Availability availability) {
    }

    private static final Duration DOWNLOAD_VALIDITY = Duration.ofMinutes(10);

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final StageRepository stages;
    private final PipelineService pipeline;
    private final OfferCatalog offers;
    private final Candidates candidates;
    private final Consents consents;
    private final Messaging messaging;
    private final UserDirectory users;
    private final ApplicationNotifier notifier;
    private final ApplicationEventPublisher publisher;
    private final AuditTrail audit;
    private final CompanyDirectory companies;
    private final TrackingLinks links;
    private final Quotas quotas;
    private final Clock clock;

    ApplicationService(JobApplicationRepository applications, ApplicationEventRepository events,
            StageRepository stages, PipelineService pipeline, OfferCatalog offers, Candidates candidates,
            Consents consents, Messaging messaging, UserDirectory users, ApplicationNotifier notifier,
            ApplicationEventPublisher publisher, AuditTrail audit, CompanyDirectory companies, TrackingLinks links,
            Quotas quotas, Clock clock) {
        this.applications = applications;
        this.events = events;
        this.stages = stages;
        this.pipeline = pipeline;
        this.offers = offers;
        this.candidates = candidates;
        this.consents = consents;
        this.messaging = messaging;
        this.users = users;
        this.notifier = notifier;
        this.publisher = publisher;
        this.audit = audit;
        this.companies = companies;
        this.links = links;
        this.quotas = quotas;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationRef requireVisible(UUID applicationId, CurrentUser user) {
        JobApplication application = require(applicationId);
        visibleOffer(application.getOfferId(), user);
        return ref(application);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ApplicationRef> find(UUID applicationId) {
        return applications.findById(applicationId).map(ApplicationService::ref);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationRef> byOffer(UUID offerId) {
        List<JobApplication> list = applications.findByOfferIdOrderByAppliedAtDesc(offerId).stream()
                .filter(a -> a.getStatus() != ApplicationStatus.MERGED)
                .toList();
        Set<UUID> erased = anonymized(list);
        return list.stream()
                .filter(a -> !erased.contains(a.getCandidateId()))
                .map(ApplicationService::ref)
                .toList();
    }

    @Override
    public void markHired(UUID applicationId) {
        JobApplication application = require(applicationId);
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            return;
        }
        List<Stage> pipeline = stages.findByOfferIdOrderByPosition(application.getOfferId());
        pipeline.stream().filter(s -> s.getKind() == StageKind.HIRED).findFirst().ifPresent(hired -> {
            String from = pipeline.stream().filter(s -> s.getId().equals(application.getStageId()))
                    .map(Stage::getName).findFirst().orElse("");
            application.moveTo(hired, clock.instant());
            events.save(new ApplicationEvent(applicationId, ApplicationEvent.Type.STAGE_CHANGED, null,
                    Map.of("from", from, "to", hired.getName())));
            audit.record("application.stage_changed", "application", applicationId,
                    Map.of("stageId", hired.getId().toString()));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canSee(UUID applicationId, CurrentUser user) {
        return applications.findById(applicationId)
                .map(a -> canSee(offers.get(a.getOfferId()), user))
                .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationRef> byIds(Collection<UUID> ids) {
        List<JobApplication> list = applications.findAllById(ids).stream()
                .filter(a -> a.getStatus() != ApplicationStatus.MERGED)
                .toList();
        Set<UUID> erased = anonymized(list);
        return list.stream()
                .filter(a -> !erased.contains(a.getCandidateId()))
                .map(ApplicationService::ref)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StageRef> stages(UUID offerId) {
        return stages.findByOfferIdOrderByPosition(offerId).stream()
                .map(s -> new StageRef(s.getId(), s.getName(), s.getKind()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApplicationRef> byDocument(UUID documentId) {
        return applications.findByCvDocumentId(documentId).stream().map(ApplicationService::ref).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Candidacy> history(UUID candidateId) {
        return applications.findByCandidateIdOrderByAppliedAtDesc(candidateId).stream()
                .filter(a -> a.getStatus() != ApplicationStatus.MERGED)
                .map(a -> new Candidacy(a.getId(), a.getOfferId(), a.getCvDocumentId(), a.getStatus(),
                        a.getAppliedAt(), a.getAvailability(), a.getCoverLetter(),
                        // Seules les réponses qui disent quelque chose se cherchent : ni « oui » ni un nombre.
                        a.getAnswers().stream()
                                .filter(r -> r.type() == QuestionType.TEXT || r.type() == QuestionType.CHOICE)
                                .map(Answer::value).toList()))
                .toList();
    }

    @Override
    public List<CandidateApplication> forCandidate(UUID candidateId, String locale) {
        List<JobApplication> mine = applications.findByCandidateIdOrderByAppliedAtDesc(candidateId).stream()
                .filter(a -> a.getStatus() != ApplicationStatus.MERGED)
                .toList();
        Map<UUID, OfferView> byId = offers.byIds(mine.stream().map(JobApplication::getOfferId).toList());
        return mine.stream().map(a -> {
            OfferView offer = byId.get(a.getOfferId());
            Translation translation = offer.translations().getOrDefault(locale,
                    offer.translations().get(a.getLocale()));
            return new CandidateApplication(a.getId(), translation == null ? offer.title() : translation.title(),
                    TrackingService.statusOf(a, pipeline.ensure(offer.id())), a.getAppliedAt(), a.getUpdatedAt(),
                    links.token(a.getId(), a.getTrackingVersion()));
        }).toList();
    }

    static ApplicationRef ref(JobApplication a) {
        return new ApplicationRef(a.getId(), a.getOfferId(), a.getCandidateId(), a.getCvDocumentId(), a.getStatus(),
                a.getExpectedSalary(), a.getStageId(), a.getLocale());
    }

    @Override
    @Transactional(readOnly = true)
    public String trackingUrl(UUID applicationId) {
        return links.url(require(applicationId));
    }

    @Override
    public void recordActivity(UUID applicationId, Activity activity, UUID actorId, Map<String, String> details) {
        events.save(new ApplicationEvent(applicationId, ApplicationEvent.Type.valueOf(activity.name()), actorId,
                details));
    }

    @Override
    public void applyScore(UUID applicationId, Integer score, List<UnmetCriterion> unmet) {
        applications.findById(applicationId)
                .ifPresent(a -> a.applyScore(score, unmet.stream().map(KnockoutReason::criterion).toList()));
    }

    /** Toutes les candidatures d'une offre : le tableau les filtre et les trie côté navigateur. */
    public Board board(UUID offerId, CurrentUser user) {
        OfferView offer = visibleOffer(offerId, user);
        // Les doublons fusionnés restent dans l'historique de la fiche, pas dans le tableau.
        List<JobApplication> list = applications.findByOfferIdOrderByAppliedAtDesc(offerId).stream()
                .filter(a -> a.getStatus() != ApplicationStatus.MERGED)
                .toList();
        List<UUID> ids = list.stream().map(JobApplication::getCandidateId).toList();
        Map<UUID, CandidateView> people = candidates.byIds(ids);
        Set<UUID> flagged = user.role() == Role.HIRING_MANAGER ? Set.of() : candidates.withPossibleDuplicates(ids);
        Set<UUID> written = withNewMessages(list.stream().map(JobApplication::getId).toList());
        List<Card> cards = list.stream().filter(a -> !people.get(a.getCandidateId()).anonymized()).map(a -> {
            CandidateView candidate = people.get(a.getCandidateId());
            return new Card(a.getId(), a.getCandidateId(), candidate.firstName(), candidate.lastName(),
                    candidate.email(), candidate.city(), a.getStageId(), a.getStatus(), a.getSource(),
                    a.getKnockoutStatus(), a.getRejectionReason(), a.getAppliedAt(), a.getStageChangedAt(),
                    a.getScore(), a.getAvailability(), flagged.contains(a.getCandidateId()),
                    written.contains(a.getId()));
        }).toList();
        return new Board(offer.id(), offer.title(), offer.status(), pipeline.pipeline(offerId), cards,
                list.size() - cards.size());
    }

    /** Parmi ces candidatures, celles où un message du candidat attend d'être lu. */
    private Set<UUID> withNewMessages(List<UUID> ids) {
        Map<UUID, UUID> keptBy = applications.lineage(ids);
        return messaging.withUnreadReplies(keptBy.keySet()).stream().map(keptBy::get).collect(Collectors.toSet());
    }

    /** L'équipe a lu les messages du candidat. */
    public void markMessagesRead(UUID id, CurrentUser user) {
        visibleOffer(require(id).getOfferId(), user);
        messaging.markRepliesRead(applications.lineage(List.of(id)).keySet(), user.userId());
    }

    public Detail detail(UUID id, CurrentUser user) {
        JobApplication application = require(id);
        OfferView offer = visibleOffer(application.getOfferId(), user);
        CandidateView candidate = candidates.get(application.getCandidateId());

        List<ApplicationEvent> history = events.findByApplicationIdOrderByCreatedAtDesc(id);
        Map<UUID, UserView> actors = users.byIds(history.stream().map(ApplicationEvent::getActorId)
                .filter(Objects::nonNull).distinct().toList());
        List<EventView> timeline = history.stream().map(e -> new EventView(e.getId(), e.getType(),
                e.getActorId() == null || !actors.containsKey(e.getActorId())
                        ? null : actors.get(e.getActorId()).fullName(),
                e.getDetails(), e.getCreatedAt())).toList();

        List<JobApplication> others = applications.findByCandidateIdOrderByAppliedAtDesc(candidate.id()).stream()
                .filter(a -> !a.getId().equals(id))
                .toList();
        Map<UUID, OfferView> otherOffers = offers.byIds(others.stream().map(JobApplication::getOfferId).toList());
        List<OtherApplication> other = others.stream()
                .filter(a -> canSee(otherOffers.get(a.getOfferId()), user))
                .map(a -> new OtherApplication(a.getId(), a.getOfferId(), otherOffers.get(a.getOfferId()).title(),
                        a.getStatus(), a.getAppliedAt()))
                .toList();

        audit.record("application.viewed", "application", id);
        return new Detail(id, offer.id(), offer.title(), application.getStageId(), pipeline.pipeline(offer.id()),
                application.getStatus(), application.getSource(), application.getSourceDetail(),
                application.getLocale(), application.getAppliedAt(), application.getUpdatedAt(),
                application.getKnockoutStatus(), application.getKnockoutReasons(), application.getRejectionReason(),
                application.getRejectionComment(), application.getCoverLetter(), application.getAnswers(), candidate,
                application.getCvDocumentId(), candidates.documents(candidate.id()), timeline,
                messaging.history(applications.lineage(List.of(id)).keySet()), consents.of(candidate.id()), other,
                application.getScore(),
                application.getExpectedSalary(), application.getAvailability(), candidates.mergedInto(candidate.id()),
                application.getMergedInto());
    }

    public ActionResult move(List<UUID> ids, UUID stageId, CurrentUser user) {
        Stage target = stages.findById(stageId)
                .filter(s -> s.getOfferId() != null)
                .orElseThrow(() -> ApiException.notFound("pipeline.stage_not_found", "Étape introuvable"));
        List<JobApplication> selection = requireAll(ids);
        if (selection.stream().anyMatch(a -> !a.getOfferId().equals(target.getOfferId()))) {
            throw ApiException.badRequest("application.stage_mismatch",
                    "Cette étape appartient à une autre offre");
        }
        OfferView offer = offers.get(target.getOfferId());
        Map<UUID, String> names = stages.findByOfferIdOrderByPosition(target.getOfferId()).stream()
                .collect(Collectors.toMap(Stage::getId, Stage::getName));
        Set<UUID> erased = anonymized(selection);
        int updated = 0;
        for (JobApplication application : selection) {
            if (!application.isOpen() || application.getStageId().equals(stageId)
                    || erased.contains(application.getCandidateId())) {
                continue;
            }
            String from = names.get(application.getStageId());
            application.moveTo(target, clock.instant());
            record(application, ApplicationEvent.Type.STAGE_CHANGED, user,
                    Map.of("from", from, "to", target.getName()));
            audit.record("application.stage_changed", "application", application.getId(),
                    Map.of("stageId", stageId.toString()));
            if (target.getEmailTemplate() != null) {
                notifier.notifyStage(target, application, candidates.get(application.getCandidateId()), offer,
                        user.userId());
            }
            entered(application, target);
            updated++;
        }
        return new ActionResult(updated, selection.size() - updated);
    }

    @Override
    public void advanceAfterTest(UUID applicationId, UUID assessmentId) {
        JobApplication application = require(applicationId);
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            return;
        }
        List<Stage> steps = stages.findByOfferIdOrderByPosition(application.getOfferId());
        for (int index = 0; index + 1 < steps.size(); index++) {
            Stage current = steps.get(index);
            if (current.getId().equals(application.getStageId()) && current.getAutoAdvance() == AutoAdvance.TEST_PASSED
                    && assessmentId.equals(current.getAssessmentId())) {
                Stage next = steps.get(index + 1);
                application.moveTo(next, clock.instant());
                events.save(new ApplicationEvent(applicationId, ApplicationEvent.Type.STAGE_CHANGED, null,
                        Map.of("from", current.getName(), "to", next.getName(), "rule", "test")));
                audit.record("application.stage_changed", "application", applicationId,
                        Map.of("stageId", next.getId().toString()));
                if (next.getEmailTemplate() != null) {
                    notifier.notifyStage(next, application, candidates.get(application.getCandidateId()),
                            offers.get(application.getOfferId()), null);
                }
                entered(application, next);
                return;
            }
        }
    }

    private void entered(JobApplication application, Stage stage) {
        if (stage.getAssessmentId() != null) {
            publisher.publishEvent(
                    new TestStageEntered(application.getId(), stage.getId(), stage.getAssessmentId()));
        }
    }

    /** Un refus est toujours la décision d'une personne (§6 et §8 du cahier des charges). */
    public ActionResult reject(List<UUID> ids, RejectionReason reason, String comment, boolean sendEmail,
            CurrentUser user) {
        List<JobApplication> selection = requireAll(ids);
        Map<UUID, OfferView> byId = offers.byIds(selection.stream().map(JobApplication::getOfferId).toList());
        Set<UUID> erased = anonymized(selection);
        int updated = 0;
        for (JobApplication application : selection) {
            if (application.getStatus() != ApplicationStatus.ACTIVE || erased.contains(application.getCandidateId())) {
                continue;
            }
            application.reject(reason, blankToNull(comment), clock.instant());
            record(application, ApplicationEvent.Type.REJECTED, user, Map.of("reason", reason.name()));
            audit.record("application.rejected", "application", application.getId(),
                    Map.of("reason", reason.name()));
            publisher.publishEvent(new ApplicationClosed(application.getId(), ApplicationStatus.REJECTED));
            if (sendEmail) {
                notifier.notify(Messaging.APPLICATION_REJECTED, application,
                        candidates.get(application.getCandidateId()), byId.get(application.getOfferId()), null,
                        user.userId());
            }
            updated++;
        }
        return new ActionResult(updated, selection.size() - updated);
    }

    public void reopen(UUID id, CurrentUser user) {
        JobApplication application = require(id);
        requireIdentified(application);
        if (application.getStatus() != ApplicationStatus.REJECTED) {
            throw ApiException.conflict("application.not_rejected", "Seule une candidature refusée peut être rouverte");
        }
        if (applications.findFirstByOfferIdAndCandidateIdAndStatusIn(application.getOfferId(),
                application.getCandidateId(), ApplyService.OPEN).isPresent()) {
            throw duplicateActive();
        }
        Stage stage = stages.findById(application.getStageId()).orElseThrow();
        application.reopen(stage, clock.instant());
        record(application, ApplicationEvent.Type.REOPENED, user, Map.of());
        audit.record("application.reopened", "application", id);
    }

    /** Le recruteur garde une candidature malgré une réponse éliminatoire. */
    public void keep(UUID id, CurrentUser user) {
        JobApplication application = requireCurrent(id);
        if (application.getKnockoutStatus() != KnockoutStatus.TO_REVIEW) {
            throw ApiException.conflict("application.knockout_not_pending", "Rien à valider sur cette candidature");
        }
        application.keepDespiteKnockout(clock.instant());
        record(application, ApplicationEvent.Type.KNOCKOUT_OVERRIDDEN, user, Map.of());
        audit.record("application.knockout_overridden", "application", id);
    }

    public void sendMessage(UUID id, String templateKey, String subject, String body, CurrentUser user) {
        JobApplication application = requireCurrent(id);
        CandidateView candidate = candidates.get(application.getCandidateId());
        if (candidate.email() == null) {
            throw ApiException.conflict("candidate.no_email", "Ce candidat n'a pas d'adresse e-mail");
        }
        OfferView offer = offers.get(application.getOfferId());
        String stage = stages.findById(application.getStageId()).map(Stage::getName).orElse(null);
        Map<String, String> details = new LinkedHashMap<>();
        if (templateKey != null) {
            notifier.notify(templateKey, application, candidate, offer, stage, user.userId());
            details.put("template", templateKey);
        } else {
            if (subject == null || subject.isBlank() || body == null || body.isBlank()) {
                throw ApiException.badRequest("message.empty", "Saisissez un objet et un message");
            }
            notifier.write(subject, body, application, candidate, offer, stage, user.userId());
            details.put("subject", subject.strip());
        }
        record(application, ApplicationEvent.Type.MESSAGE_SENT, user, details);
    }

    /** Une candidature fusionnée n'est plus qu'un historique : on agit sur celle qui l'a reprise. */
    private JobApplication requireCurrent(UUID id) {
        JobApplication application = require(id);
        if (application.getStatus() == ApplicationStatus.MERGED) {
            throw ApiException.conflict("application.merged", "Cette candidature a été fusionnée avec une autre");
        }
        requireIdentified(application);
        return application;
    }

    /** Ajout par un recruteur : cooptation, candidature reçue par e-mail, profil proposé par un cabinet. */
    public UUID addManually(UUID offerId, ManualApplication input, Uploads.Upload cv, CurrentUser user) {
        OfferView offer = offers.get(offerId);
        if (offer.status() == OfferStatus.ARCHIVED) {
            throw ApiException.conflict("offer.archived", "Cette offre est archivée");
        }
        if (!quotas.acceptingApplications()) {
            throw ApiException.conflict("applications.paused", "Les candidatures sont momentanément fermées");
        }
        CandidateView candidate = candidates.register(input.candidate());
        String locale = input.candidate().locale() == null
                ? companies.get(TenantContext.require()).defaultLocale()
                : input.candidate().locale();
        if (applications.findFirstByOfferIdAndCandidateIdAndStatusIn(offerId, candidate.id(), ApplyService.OPEN)
                .isPresent()) {
            throw duplicateActive();
        }
        Stage first = pipeline.ensure(offerId).getFirst();
        UUID document = cv == null ? null : candidates.addDocument(candidate.id(), DocumentKind.CV, cv).id();
        JobApplication application = new JobApplication(offerId, candidate.id(), first.getId(), input.source(),
                blankToNull(input.sourceDetail()), document, null, List.of(), List.of(), locale,
                clock.instant());
        application.preferences(input.expectedSalary(), input.availability());
        applications.saveAndFlush(application);
        record(application, ApplicationEvent.Type.ADDED_MANUALLY, user, Map.of());
        entered(application, first);
        audit.record("application.added", "application", application.getId());
        if (input.sendEmail()) {
            notifier.notify(Messaging.APPLICATION_RECEIVED, application, candidate, offer, null, user.userId());
        }
        if (document != null) {
            publisher.publishEvent(new ApplicationReceived(application.getId(), candidate.id(), offerId, document));
        }
        return application.getId();
    }

    @Override
    public UUID addReferred(UUID offerId, CandidateContact contact, String agencyName, Uploads.Upload cv,
            CurrentUser user) {
        return addManually(offerId,
                new ManualApplication(contact, ApplicationSource.AGENCY, agencyName, false, null, null), cv, user);
    }

    @Override
    public void retractReferred(UUID applicationId) {
        JobApplication application = applications.findById(applicationId).orElse(null);
        if (application == null || application.getStatus() == ApplicationStatus.HIRED) {
            return;
        }
        if (application.isOpen()) {
            application.withdraw(clock.instant());
            events.save(new ApplicationEvent(applicationId, ApplicationEvent.Type.WITHDRAWN, null, Map.of()));
            publisher.publishEvent(new ApplicationClosed(applicationId, ApplicationStatus.WITHDRAWN));
        }
        UUID document = application.getCvDocumentId();
        if (document != null && applications.findByCvDocumentId(document).size() == 1) {
            application.detachCv();
            applications.flush();
            candidates.removeDocument(document);
        }
    }

    /** Lien de téléchargement de courte durée ; chaque consultation est journalisée (E3). */
    public String documentToken(UUID applicationId, UUID documentId, CurrentUser user) {
        JobApplication application = require(applicationId);
        visibleOffer(application.getOfferId(), user);
        if (candidates.documents(application.getCandidateId()).stream().noneMatch(d -> d.id().equals(documentId))) {
            throw ApiException.notFound("document.not_found", "Document introuvable");
        }
        audit.record("candidate.document_viewed", "candidate", application.getCandidateId(),
                Map.of("documentId", documentId.toString()));
        return candidates.downloadToken(documentId, DOWNLOAD_VALIDITY);
    }

    @Transactional(readOnly = true)
    public List<OfferCounts> counts(Collection<UUID> offerIds, CurrentUser user) {
        Map<UUID, OfferView> visible = offers.byIds(offerIds).values().stream()
                .filter(o -> canSee(o, user))
                .collect(Collectors.toMap(OfferView::id, Function.identity()));
        if (visible.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<JobApplicationRepository.OfferCount>> rows = applications.countByOffer(visible.keySet())
                .stream().collect(Collectors.groupingBy(JobApplicationRepository.OfferCount::offerId));
        return visible.keySet().stream().map(offerId -> {
            List<JobApplicationRepository.OfferCount> list = rows.getOrDefault(offerId, List.of());
            return new OfferCounts(offerId, sum(list, EnumSet.complementOf(EnumSet.of(ApplicationStatus.MERGED))),
                    sum(list, Set.of(ApplicationStatus.ACTIVE)), sum(list, Set.of(ApplicationStatus.HIRED)));
        }).toList();
    }

    private static long sum(List<JobApplicationRepository.OfferCount> rows, Set<ApplicationStatus> statuses) {
        return rows.stream().filter(r -> statuses.contains(r.status()))
                .mapToLong(JobApplicationRepository.OfferCount::total).sum();
    }

    private JobApplication require(UUID id) {
        return applications.findById(id).orElseThrow(ApplicationService::notFound);
    }

    /** On n'agit plus sur une candidature dont les données ont été effacées. */
    private void requireIdentified(JobApplication application) {
        if (candidates.get(application.getCandidateId()).anonymized()) {
            throw ApiException.conflict("candidate.anonymized", "Les données de ce candidat ont été effacées");
        }
    }

    /** Parmi ces candidatures, les personnes dont l'identité a été effacée. */
    private Set<UUID> anonymized(List<JobApplication> list) {
        return candidates.byIds(list.stream().map(JobApplication::getCandidateId).distinct().toList()).values()
                .stream()
                .filter(CandidateView::anonymized)
                .map(CandidateView::id)
                .collect(Collectors.toSet());
    }

    private List<JobApplication> requireAll(List<UUID> ids) {
        List<JobApplication> found = applications.findAllById(ids);
        if (found.size() != ids.stream().distinct().count()) {
            throw notFound();
        }
        return found;
    }

    /** Un responsable de recrutement ne voit que les candidatures des offres qui lui sont confiées. */
    private OfferView visibleOffer(UUID offerId, CurrentUser user) {
        OfferView offer = offers.get(offerId);
        if (!canSee(offer, user)) {
            throw ApiException.notFound("offer.not_found", "Offre introuvable");
        }
        return offer;
    }

    private static boolean canSee(OfferView offer, CurrentUser user) {
        return offer != null && (user.role() != Role.HIRING_MANAGER || user.userId().equals(offer.managerId()));
    }

    private void record(JobApplication application, ApplicationEvent.Type type, CurrentUser user,
            Map<String, String> details) {
        events.save(new ApplicationEvent(application.getId(), type, user.userId(), details));
    }

    private static ApiException notFound() {
        return ApiException.notFound("application.not_found", "Candidature introuvable");
    }

    private static ApiException duplicateActive() {
        return ApiException.conflict("application.duplicate_active",
                "Ce candidat a déjà une candidature en cours sur cette offre");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

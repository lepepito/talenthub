package ma.talenthub.applications.domain;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.applications.ApplicationReceived;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.AutoAdvance;
import ma.talenthub.applications.KnockoutStatus;
import ma.talenthub.applications.TestStageEntered;
import ma.talenthub.candidates.CandidateContact;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentKind;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.compliance.SelfDeclarations;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.IntegrationClient;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Dépôt d'une candidature depuis le site carrière, sans compte. */
@Service
@Transactional
public class ApplyService {

    static final List<ApplicationStatus> OPEN = List.of(ApplicationStatus.ACTIVE, ApplicationStatus.HIRED);

    private final OfferCatalog offers;
    private final Candidates candidates;
    private final Consents consents;
    private final SelfDeclarations declarations;
    private final PipelineService pipeline;
    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final ApplicationNotifier notifier;
    private final ApplicationEventPublisher publisher;
    private final AuditTrail audit;
    private final Quotas quotas;
    private final Clock clock;

    ApplyService(OfferCatalog offers, Candidates candidates, Consents consents, SelfDeclarations declarations,
            PipelineService pipeline,
            JobApplicationRepository applications, ApplicationEventRepository events, ApplicationNotifier notifier,
            ApplicationEventPublisher publisher, AuditTrail audit, Quotas quotas, Clock clock) {
        this.offers = offers;
        this.candidates = candidates;
        this.consents = consents;
        this.declarations = declarations;
        this.pipeline = pipeline;
        this.applications = applications;
        this.events = events;
        this.notifier = notifier;
        this.publisher = publisher;
        this.audit = audit;
        this.quotas = quotas;
        this.clock = clock;
    }

    /**
     * Enregistre la candidature. Si la personne a déjà une candidature en cours sur cette offre,
     * rien n'est créé : elle reçoit son lien de suivi par e-mail, et la réponse reste la même.
     *
     * @param cv       CV joint, ou {@code null} pour reprendre celui du profil
     * @param signedIn candidat connecté à son espace, ou {@code null}
     */
    public void apply(CompanyView company, String offerSlug, ApplicationRequest request, Uploads.Upload cv,
            UUID signedIn) {
        receive(company, offerSlug, request, cv, signedIn,
                new Origin(sourceOf(request.source()), blankToNull(request.source()), true), Map.of());
    }

    /**
     * Candidature envoyée par l'API d'un partenaire : sa source est celle de sa clé (A4). L'accord pour
     * le vivier n'est pas pris par son intermédiaire ; il se demande ensuite au candidat.
     */
    public void applyFromPartner(CompanyView company, String offerSlug, ApplicationRequest request, Uploads.Upload cv,
            IntegrationClient partner) {
        receive(company, offerSlug, request, cv, null,
                new Origin(ApplicationSource.valueOf(partner.channel()), partner.name(), false),
                Map.of("partner", partner.name()));
    }

    /**
     * D'où vient la candidature.
     *
     * @param byCandidate le candidat a rempli le formulaire lui-même : les questions obligatoires sont
     *                    exigées et son accord pour le vivier est enregistré
     */
    private record Origin(ApplicationSource source, String detail, boolean byCandidate) {
    }

    private void receive(CompanyView company, String offerSlug, ApplicationRequest request, Uploads.Upload cv,
            UUID signedIn, Origin origin, Map<String, Object> auditDetails) {
        OfferView offer = offers.findOpen(offerSlug)
                .orElseThrow(() -> ApiException.notFound("offer.not_found", "Offre introuvable ou clôturée"));
        if (!quotas.acceptingApplications()) {
            throw ApiException.conflict("applications.paused", "Les candidatures sont momentanément fermées");
        }
        if (!request.consent()) {
            throw ApiException.badRequest("application.consent_required",
                    "Votre accord est nécessaire pour traiter la candidature");
        }
        List<Answer> answers = Screening.answers(offer.questions(), request.answers(), origin.byCandidate());
        String locale = request.locale() == null ? company.defaultLocale() : request.locale();
        CandidateView candidate = candidates.register(new CandidateContact(request.firstName(), request.lastName(),
                request.email(), request.phone(), request.city(), locale));

        var existing = applications.findFirstByOfferIdAndCandidateIdAndStatusIn(offer.id(), candidate.id(), OPEN);
        if (existing.isPresent()) {
            record(existing.get(), ApplicationEvent.Type.DUPLICATE_ATTEMPT, Map.of());
            notifier.notify(Messaging.APPLICATION_DUPLICATE, existing.get(), candidate, offer, null, null);
            return;
        }

        List<Stage> stages = pipeline.ensure(offer.id());
        UUID document = cv != null
                ? candidates.addDocument(candidate.id(), DocumentKind.CV, cv).id()
                : savedCv(candidate.id(), signedIn);
        JobApplication application = new JobApplication(offer.id(), candidate.id(), stages.getFirst().getId(),
                origin.source(), origin.detail(), document,
                blankToNull(request.coverLetter()), answers, Screening.failures(offer.questions(), answers), locale,
                clock.instant());
        application.preferences(request.expectedSalary(), request.availability());
        applications.saveAndFlush(application);
        record(application, ApplicationEvent.Type.RECEIVED, Map.of());

        consents.grant(candidate.id(), application.getId(), ConsentPurpose.APPLICATION, locale);
        if (request.talentPool() && origin.byCandidate()) {
            consents.grant(candidate.id(), application.getId(), ConsentPurpose.TALENT_POOL, locale);
        }
        if (company.equityQuestionnaire() && origin.byCandidate()) {
            declarations.record(application.getId(),
                    new SelfDeclarations.Declaration(request.gender(), request.ageRange()));
        }
        notifier.notify(Messaging.APPLICATION_RECEIVED, application, candidate, offer, null, null);
        advanceAutomatically(application, candidate, offer, stages);
        stages.stream()
                .filter(s -> s.getId().equals(application.getStageId()) && s.getAssessmentId() != null)
                .findFirst()
                .ifPresent(s -> publisher.publishEvent(
                        new TestStageEntered(application.getId(), s.getId(), s.getAssessmentId())));
        audit.record("application.received", "application", application.getId(), auditDetails);
        publisher.publishEvent(new ApplicationReceived(application.getId(), candidate.id(), offer.id(), document));
    }

    /** Le dernier CV du profil : réservé à la personne connectée qui postule avec sa propre adresse. */
    private UUID savedCv(UUID candidateId, UUID signedIn) {
        Optional<DocumentView> saved = candidateId.equals(signedIn)
                ? candidates.documents(candidateId).stream().filter(d -> d.kind() == DocumentKind.CV).findFirst()
                : Optional.empty();
        return saved.map(DocumentView::id)
                .orElseThrow(() -> ApiException.badRequest("upload.missing", "Joignez votre CV"));
    }

    /** Règles du pipeline appliquées à la réception (B2). */
    private void advanceAutomatically(JobApplication application, CandidateView candidate, OfferView offer,
            List<Stage> stages) {
        int index = 0;
        while (index + 1 < stages.size() && stages.get(index).getAutoAdvance() == AutoAdvance.KNOCKOUT_PASSED
                && application.getKnockoutStatus() == KnockoutStatus.PASSED) {
            Stage next = stages.get(++index);
            application.moveTo(next, clock.instant());
            record(application, ApplicationEvent.Type.STAGE_CHANGED,
                    Map.of("from", stages.get(index - 1).getName(), "to", next.getName(), "rule", "knockout"));
            notifier.notifyStage(next, application, candidate, offer, null);
        }
    }

    private void record(JobApplication application, ApplicationEvent.Type type, Map<String, String> details) {
        events.save(new ApplicationEvent(application.getId(), type, null, details));
    }

    /** Origine déduite du paramètre « source » du lien suivi par le candidat (A4). */
    static ApplicationSource sourceOf(String source) {
        String value = source == null ? "" : source.toLowerCase(Locale.ROOT);
        if (value.matches(".*(linkedin|facebook|instagram|twitter|x\\.com|tiktok).*")) {
            return ApplicationSource.SOCIAL_NETWORK;
        }
        if (value.matches(".*(rekrute|indeed|emploi|anapec|jobboard|stagiaires|optioncarriere).*")) {
            return ApplicationSource.JOB_BOARD;
        }
        if (value.matches(".*(referral|cooptation|recommandation).*")) {
            return ApplicationSource.REFERRAL;
        }
        return ApplicationSource.CAREER_SITE;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}

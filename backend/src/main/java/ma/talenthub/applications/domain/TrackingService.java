package ma.talenthub.applications.domain;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.applications.ApplicationClosed;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.ApplicationStatus;
import ma.talenthub.applications.CandidateLinks;
import ma.talenthub.applications.PublicStatus;
import ma.talenthub.applications.StageKind;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.compliance.DataRights;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.Translation;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Suivi d'une candidature par le candidat, avec son lien personnel. */
@Service
@Transactional
public class TrackingService implements CandidateLinks {

    /** Un échange, tel que le candidat le relit : sans expéditeur ni état d'envoi. */
    public record ThreadItem(boolean fromCandidate, String subject, String body, Instant at) {
    }

    /**
     * @param talentPool      a accepté que son profil soit gardé pour d'autres postes
     * @param retentionMonths durée de conservation des données annoncée au candidat
     */
    public record TrackingView(String companyName, String companySlug, String brandColor, String offerTitle,
            String offerSlug, boolean offerOpen, String firstName, PublicStatus status, List<PublicStatus> steps,
            Instant appliedAt, Instant updatedAt, boolean canWithdraw, String locale, boolean talentPool,
            int retentionMonths) {
    }

    private final JobApplicationRepository applications;
    private final ApplicationEventRepository events;
    private final PipelineService pipeline;
    private final OfferCatalog offers;
    private final Candidates candidates;
    private final CompanyDirectory companies;
    private final ApplicationNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;
    private final TrackingLinks links;
    private final ApplicationEventPublisher publisher;
    private final Consents consents;
    private final DataRights dataRights;
    private final Messaging messaging;
    private final UserDirectory users;
    private final UrlProperties urls;

    TrackingService(JobApplicationRepository applications, ApplicationEventRepository events, PipelineService pipeline,
            OfferCatalog offers, Candidates candidates, CompanyDirectory companies, ApplicationNotifier notifier,
            AuditTrail audit, Clock clock, TrackingLinks links, ApplicationEventPublisher publisher,
            Consents consents, DataRights dataRights, Messaging messaging, UserDirectory users, UrlProperties urls) {
        this.applications = applications;
        this.events = events;
        this.pipeline = pipeline;
        this.offers = offers;
        this.candidates = candidates;
        this.companies = companies;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
        this.links = links;
        this.publisher = publisher;
        this.consents = consents;
        this.dataRights = dataRights;
        this.messaging = messaging;
        this.users = users;
        this.urls = urls;
    }

    @Override
    public Optional<Link> read(String token) {
        return links.read(token).map(r -> new Link(r.tenantId(), r.applicationId(), r.version()));
    }

    @Override
    @Transactional(readOnly = true)
    public ApplicationRef resolve(Link link) {
        return ApplicationService.ref(current(require(
                new TrackingLinks.Reference(link.tenantId(), link.applicationId(), link.version()))));
    }

    public TrackingView track(TrackingLinks.Reference link) {
        JobApplication application = current(require(link));
        CompanyView company = companies.get(TenantContext.require());
        OfferView offer = offers.get(application.getOfferId());
        CandidateView candidate = candidates.get(application.getCandidateId());
        Translation translation = offer.translations().get(application.getLocale());

        List<Stage> stages = pipeline.ensure(offer.id());
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of(company.timezone()));
        boolean open = offer.status() == OfferStatus.PUBLISHED
                && (offer.closesOn() == null || !offer.closesOn().isBefore(today));
        return new TrackingView(company.name(), company.slug(), company.brandColor(),
                translation == null ? offer.title() : translation.title(), offer.slug(), open, candidate.firstName(),
                statusOf(application, stages), steps(stages), application.getAppliedAt(), application.getUpdatedAt(),
                application.getStatus() == ApplicationStatus.ACTIVE, application.getLocale(), inTalentPool(candidate),
                company.retentionMonths());
    }

    public void withdraw(TrackingLinks.Reference link) {
        JobApplication application = current(require(link));
        if (application.getStatus() != ApplicationStatus.ACTIVE) {
            throw ApiException.conflict("application.closed", "Cette candidature n'est plus en cours");
        }
        application.withdraw(clock.instant());
        events.save(new ApplicationEvent(application.getId(), ApplicationEvent.Type.WITHDRAWN, null, Map.of()));
        notifier.notify(Messaging.APPLICATION_WITHDRAWN, application, candidates.get(application.getCandidateId()),
                offers.get(application.getOfferId()), null, null);
        audit.record("application.withdrawn", "application", application.getId());
        publisher.publishEvent(new ApplicationClosed(application.getId(), ApplicationStatus.WITHDRAWN));
    }

    /** Envoie à l'adresse du candidat le lien pour récupérer ou effacer ses données. */
    public void requestData(TrackingLinks.Reference link, DataRights.Request request) {
        JobApplication application = current(require(link));
        dataRights.sendLink(application.getCandidateId(), request, application.getLocale());
    }

    /** Accord donné depuis le lien personnel, par exemple à la demande du recruteur. */
    public void joinTalentPool(TrackingLinks.Reference link) {
        JobApplication application = current(require(link));
        CandidateView candidate = candidates.get(application.getCandidateId());
        if (candidate.anonymized()) {
            throw ApiException.notFound("link.expired", "Ce lien n'est plus valable");
        }
        if (!inTalentPool(candidate)) {
            consents.grant(candidate.id(), application.getId(), ConsentPurpose.TALENT_POOL, application.getLocale());
            audit.record("consent.granted", "candidate", candidate.id(), Map.of("purpose", "TALENT_POOL"));
        }
    }

    public void leaveTalentPool(TrackingLinks.Reference link) {
        consents.withdraw(current(require(link)).getCandidateId(), ConsentPurpose.TALENT_POOL);
    }

    /** Les messages échangés, y compris sur une candidature fusionnée dans celle-ci. */
    public List<ThreadItem> conversation(TrackingLinks.Reference link) {
        JobApplication application = current(require(link));
        return messaging.conversation(applications.lineage(List.of(application.getId())).keySet()).stream()
                .map(m -> new ThreadItem(m.direction() == MessageView.Direction.INBOUND, m.subject(), m.body(),
                        m.queuedAt()))
                .toList();
    }

    /**
     * Un message du candidat. L'équipe n'est prévenue par e-mail que s'il n'y en a pas déjà un en
     * attente de lecture : dix messages à la suite ne font pas dix e-mails.
     */
    public void reply(TrackingLinks.Reference link, String text) {
        JobApplication application = current(require(link));
        CandidateView candidate = candidates.get(application.getCandidateId());
        if (candidate.anonymized()) {
            throw ApiException.notFound("link.expired", "Ce lien n'est plus valable");
        }
        if (text == null || text.isBlank()) {
            throw ApiException.badRequest("message.empty", "Écrivez votre message");
        }
        boolean alreadyWaiting = !messaging
                .withUnreadReplies(applications.lineage(List.of(application.getId())).keySet()).isEmpty();
        messaging.receive(application.getId(), candidate.id(), text.strip());
        events.save(new ApplicationEvent(application.getId(), ApplicationEvent.Type.CANDIDATE_MESSAGE, null, Map.of()));
        audit.record("application.message_received", "application", application.getId());
        if (!alreadyWaiting) {
            OfferView offer = offers.get(application.getOfferId());
            for (UserView member : team(offer)) {
                notifier.tellTeam(member, application, candidate, offer, urls.recruiter());
            }
        }
    }

    /** La personne chargée de l'offre ; à défaut, les administrateurs de l'entreprise. */
    private List<UserView> team(OfferView offer) {
        List<UserView> active = users.activeUsers();
        List<UserView> recruiter = active.stream().filter(u -> u.id().equals(offer.recruiterId())).toList();
        return recruiter.isEmpty() ? active.stream().filter(u -> u.role() == Role.COMPANY_ADMIN).toList() : recruiter;
    }

    private boolean inTalentPool(CandidateView candidate) {
        return consents.of(candidate.id()).stream()
                .anyMatch(c -> c.purpose() == ConsentPurpose.TALENT_POOL && c.withdrawnAt() == null);
    }

    /** Après une fusion, le lien reçu par le candidat mène à la candidature gardée. */
    private JobApplication current(JobApplication application) {
        JobApplication result = application;
        for (int hop = 0; hop < 5 && result.getStatus() == ApplicationStatus.MERGED && result.getMergedInto() != null; hop++) {
            result = applications.findById(result.getMergedInto()).orElse(result);
        }
        return result;
    }

    private JobApplication require(TrackingLinks.Reference link) {
        return applications.findById(link.applicationId())
                .filter(a -> a.getTrackingVersion() == link.version())
                .orElseThrow(() -> ApiException.notFound("link.expired", "Ce lien n'est plus valable"));
    }

    static PublicStatus statusOf(JobApplication application, List<Stage> stages) {
        return switch (application.getStatus()) {
            case REJECTED -> PublicStatus.NOT_SELECTED;
            case WITHDRAWN -> PublicStatus.WITHDRAWN;
            case HIRED -> PublicStatus.HIRED;
            // Ne sert que si la candidature reprise a disparu : ne jamais annoncer un refus non décidé.
            case MERGED -> PublicStatus.IN_REVIEW;
            case ACTIVE -> stages.stream()
                    .filter(s -> s.getId().equals(application.getStageId()))
                    .findFirst()
                    .map(s -> s.getPosition() == 0 ? PublicStatus.RECEIVED : statusOf(s.getKind()))
                    .orElse(PublicStatus.IN_REVIEW);
        };
    }

    private static PublicStatus statusOf(StageKind kind) {
        return switch (kind) {
            case SCREENING, PHONE, OTHER -> PublicStatus.IN_REVIEW;
            case TEST -> PublicStatus.ASSESSMENT;
            case INTERVIEW -> PublicStatus.INTERVIEW;
            case OFFER -> PublicStatus.OFFER;
            case HIRED -> PublicStatus.HIRED;
        };
    }

    /** Parcours affiché au candidat, selon les étapes présentes dans ce pipeline. */
    private static List<PublicStatus> steps(List<Stage> stages) {
        List<PublicStatus> steps = new ArrayList<>(List.of(PublicStatus.RECEIVED, PublicStatus.IN_REVIEW));
        for (PublicStatus status : List.of(PublicStatus.ASSESSMENT, PublicStatus.INTERVIEW, PublicStatus.OFFER,
                PublicStatus.HIRED)) {
            if (stages.stream().anyMatch(s -> statusOf(s.getKind()) == status)) {
                steps.add(status);
            }
        }
        return steps;
    }
}

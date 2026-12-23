package ma.talenthub.sharing.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import ma.talenthub.applications.ApplicationRef;
import ma.talenthub.applications.Applications;
import ma.talenthub.candidates.CandidateView;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.candidates.DocumentContent;
import ma.talenthub.candidates.DocumentView;
import ma.talenthub.compliance.ConsentPurpose;
import ma.talenthub.compliance.Consents;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chez le cabinet : demander à un candidat s'il accepte d'être transmis à un client, puis suivre sa
 * réponse. Chaque changement d'état verrouille la demande, pour que la transmission et le retrait ne se
 * croisent pas.
 */
@Service
@Transactional
public class ShareService {

    /** @param unavailable en attente, mais plus acceptable : délai passé ou lien avec le client fermé */
    public record ShareView(UUID id, UUID clientId, String clientName, ProfileShare.Status status, boolean unavailable,
            Instant requestedAt, Instant expiresAt, Instant answeredAt, Instant withdrawnAt, boolean delivered,
            String presentation) {
    }

    /** Ce que le candidat lit avant de répondre : exactement ce qui serait transmis. */
    public record Offer(String agencyName, String agencyColor, String agencySlug, String agencyDomain,
            String clientName, int clientRetentionMonths, String firstName, String lastName, String email,
            String phone, String city, String cvFilename, String presentation, ProfileShare.Status status,
            boolean unavailable, Instant expiresAt, String locale) {
    }

    static final Duration VALIDITY = Duration.ofDays(30);

    private final ProfileShareRepository shares;
    private final PartnershipRepository partnerships;
    private final ReceivedProfileService received;
    private final Applications applications;
    private final Candidates candidates;
    private final Consents consents;
    private final CompanyDirectory companies;
    private final ShareLinks links;
    private final SharingNotifier notifier;
    private final JobQueue jobs;
    private final TenantScope tenantScope;
    private final AuditTrail audit;
    private final Clock clock;

    ShareService(ProfileShareRepository shares, PartnershipRepository partnerships, ReceivedProfileService received,
            Applications applications, Candidates candidates, Consents consents, CompanyDirectory companies,
            ShareLinks links, SharingNotifier notifier, JobQueue jobs, TenantScope tenantScope, AuditTrail audit,
            Clock clock) {
        this.shares = shares;
        this.partnerships = partnerships;
        this.received = received;
        this.applications = applications;
        this.candidates = candidates;
        this.consents = consents;
        this.companies = companies;
        this.links = links;
        this.notifier = notifier;
        this.jobs = jobs;
        this.tenantScope = tenantScope;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ShareView> forApplication(UUID applicationId, CurrentUser user) {
        UUID candidateId = applications.requireVisible(applicationId, user).candidateId();
        return shares.findByCandidateIdOrderByCreatedAtDesc(candidateId).stream().map(this::view).toList();
    }

    public ShareView request(UUID applicationId, UUID partnershipId, UUID documentId, String presentation,
            CurrentUser user) {
        ApplicationRef application = applications.requireVisible(applicationId, user);
        Partnership partnership = partnerships.findById(partnershipId)
                .filter(p -> p.getAgencyId().equals(TenantContext.require()))
                .orElseThrow(() -> ApiException.notFound("sharing.partnership_not_found", "Client introuvable"));
        if (partnership.getStatus() != Partnership.Status.ACTIVE) {
            throw ApiException.conflict("sharing.not_active", "Ce client n'a pas accepté de recevoir vos profils");
        }
        CandidateView candidate = candidates.get(application.candidateId());
        if (candidate.anonymized()) {
            throw ApiException.conflict("candidate.anonymized", "Les données de ce candidat ont été effacées");
        }
        if (candidate.email() == null) {
            throw ApiException.badRequest("candidate.no_email", "Ce candidat n'a pas d'adresse e-mail");
        }
        if (documentId != null && candidates.documents(candidate.id()).stream().map(DocumentView::id)
                .noneMatch(documentId::equals)) {
            throw ApiException.notFound("document.not_found", "Document introuvable");
        }
        Instant now = clock.instant();
        for (ProfileShare share : shares.findByCandidateIdOrderByCreatedAtDesc(candidate.id())) {
            if (!share.getClientId().equals(partnership.getClientId())) {
                continue;
            }
            // Une demande devenue sans objet ne bloque pas la nouvelle.
            if (share.getStatus() == ProfileShare.Status.REQUESTED && !answerable(share)) {
                share.cancel(now);
            } else if (share.getStatus() == ProfileShare.Status.REQUESTED
                    || share.getStatus() == ProfileShare.Status.ACCEPTED) {
                throw ApiException.conflict("sharing.already_shared",
                        "Une demande est déjà en attente ou acceptée pour ce client");
            }
        }
        shares.flush();
        ProfileShare share = shares.saveAndFlush(new ProfileShare(partnership, candidate.id(), documentId,
                blankToNull(presentation), user.userId(), now.plus(VALIDITY)));
        CompanyView agency = companies.get(TenantContext.require());
        notifier.requested(candidate, applicationId, companies.get(partnership.getClientId()).name(),
                links.url(agency, share.getId()), user.userId());
        audit.record("sharing.requested", "candidate", candidate.id(),
                Map.of("client", partnership.getClientId().toString()));
        return view(share);
    }

    /** Le cabinet annule sa demande, ou reprend une transmission acceptée. */
    public void cancel(UUID shareId) {
        ProfileShare share = shares.lockById(shareId)
                .orElseThrow(() -> ApiException.notFound("sharing.not_found", "Demande introuvable"));
        switch (share.getStatus()) {
            case REQUESTED -> {
                share.cancel(clock.instant());
                audit.record("sharing.cancelled", "candidate", share.getCandidateId(),
                        Map.of("client", share.getClientId().toString()));
            }
            case ACCEPTED -> revoke(share, true);
            default -> throw ApiException.conflict("sharing.closed", "Cette demande est déjà close");
        }
    }

    @Transactional(readOnly = true)
    public Offer offer(UUID shareId) {
        ProfileShare share = shares.findById(shareId).orElseThrow(ShareService::linkExpired);
        CandidateView candidate = identified(share);
        CompanyView agency = companies.get(TenantContext.require());
        CompanyView client = companies.get(share.getClientId());
        String cv = share.getDocumentId() == null ? null : candidates.documents(candidate.id()).stream()
                .filter(d -> d.id().equals(share.getDocumentId()))
                .map(DocumentView::filename)
                .findFirst()
                .orElse(null);
        return new Offer(agency.name(), agency.brandColor(), agency.slug(), agency.careerDomain(), client.name(),
                client.retentionMonths(), candidate.firstName(), candidate.lastName(), candidate.email(),
                candidate.phone(), candidate.city(), cv, share.getPresentation(), share.getStatus(),
                share.getStatus() == ProfileShare.Status.REQUESTED && !answerable(share), share.getExpiresAt(),
                Objects.requireNonNullElse(candidate.locale(), agency.defaultLocale()));
    }

    /** Le CV qui serait transmis, pour que la personne le vérifie avant de répondre. */
    @Transactional(readOnly = true)
    public DocumentContent cv(UUID shareId) {
        ProfileShare share = shares.findById(shareId).orElseThrow(ShareService::linkExpired);
        identified(share);
        if (!answerable(share) || share.getDocumentId() == null) {
            throw linkExpired();
        }
        return candidates.document(share.getDocumentId());
    }

    public void accept(UUID shareId, String locale) {
        ProfileShare share = shares.lockById(shareId).orElseThrow(ShareService::linkExpired);
        CandidateView candidate = identified(share);
        if (share.getStatus() == ProfileShare.Status.ACCEPTED) {
            return;
        }
        requireAnswerable(share);
        share.accept(clock.instant());
        consents.grant(candidate.id(), null, ConsentPurpose.AGENCY_SHARING, locale);
        jobs.enqueue(ShareDeliveryJob.TYPE, Map.of("shareId", share.getId().toString()));
        audit.record("sharing.accepted", "candidate", candidate.id(), Map.of("client", share.getClientId().toString()));
        answered(share, candidate, SharingNotifier.Answer.ACCEPTED);
    }

    public void decline(UUID shareId) {
        ProfileShare share = shares.lockById(shareId).orElseThrow(ShareService::linkExpired);
        CandidateView candidate = identified(share);
        if (share.getStatus() == ProfileShare.Status.DECLINED) {
            return;
        }
        requireAnswerable(share);
        share.decline(clock.instant());
        audit.record("sharing.declined", "candidate", candidate.id(), Map.of("client", share.getClientId().toString()));
        answered(share, candidate, SharingNotifier.Answer.DECLINED);
    }

    public void withdraw(UUID shareId) {
        ProfileShare share = shares.lockById(shareId).orElseThrow(ShareService::linkExpired);
        CandidateView candidate = identified(share);
        if (share.getStatus() == ProfileShare.Status.WITHDRAWN) {
            return;
        }
        if (share.getStatus() != ProfileShare.Status.ACCEPTED) {
            throw ApiException.conflict("sharing.closed", "Il n'y a pas d'accord à retirer");
        }
        revoke(share, true);
        answered(share, candidate, SharingNotifier.Answer.WITHDRAWN);
    }

    /** Transmet le profil au client : appelé par une tâche, une fois l'accord enregistré. */
    void deliver(UUID shareId) {
        ProfileShare share = shares.lockById(shareId).orElse(null);
        if (share == null || share.getStatus() != ProfileShare.Status.ACCEPTED || share.getDeliveredAt() != null) {
            return;
        }
        CandidateView candidate = candidates.get(share.getCandidateId());
        if (candidate.anonymized()) {
            return;
        }
        Partnership partnership = partnerships.findById(share.getPartnershipId()).orElseThrow();
        if (partnership.getStatus() != Partnership.Status.ACTIVE) {
            share.cancel(clock.instant());
            return;
        }
        CompanyView agency = companies.get(TenantContext.require());
        DocumentContent cv = share.getDocumentId() == null ? null : candidates.document(share.getDocumentId());
        IncomingProfile profile = new IncomingProfile(share.getId(), agency.id(), agency.name(), candidate.firstName(),
                candidate.lastName(), candidate.email(), candidate.phone(), candidate.city(), candidate.locale(),
                share.getPresentation(), cv);
        tenantScope.run(share.getClientId(), () -> received.receive(profile));
        share.delivered(clock.instant());
    }

    /**
     * Reprend une transmission acceptée : le client efface ce qu'il a reçu.
     *
     * @param consent met aussi à jour le registre des consentements, s'il ne reste aucun autre accord
     */
    void revoke(ProfileShare share, boolean consent) {
        share.withdraw(clock.instant());
        jobs.enqueue(ShareRetractionJob.TYPE, Map.of("shareId", share.getId().toString(),
                "clientId", share.getClientId().toString()));
        audit.record("sharing.withdrawn", "candidate", share.getCandidateId(),
                Map.of("client", share.getClientId().toString()));
        if (consent && shares.findByCandidateIdOrderByCreatedAtDesc(share.getCandidateId()).stream()
                .noneMatch(s -> s.getStatus() == ProfileShare.Status.ACCEPTED)) {
            consents.withdraw(share.getCandidateId(), ConsentPurpose.AGENCY_SHARING);
        }
    }

    private boolean answerable(ProfileShare share) {
        return share.getStatus() == ProfileShare.Status.REQUESTED && !share.expired(clock.instant())
                && partnerships.findById(share.getPartnershipId())
                        .filter(p -> p.getStatus() == Partnership.Status.ACTIVE)
                        .isPresent();
    }

    private void requireAnswerable(ProfileShare share) {
        if (!answerable(share)) {
            throw ApiException.conflict("sharing.unavailable", "Cette demande n'attend plus de réponse");
        }
    }

    private CandidateView identified(ProfileShare share) {
        CandidateView candidate = candidates.get(share.getCandidateId());
        if (candidate.anonymized()) {
            throw linkExpired();
        }
        return candidate;
    }

    private void answered(ProfileShare share, CandidateView candidate, SharingNotifier.Answer answer) {
        notifier.answered(share.getRequestedBy(), candidate, companies.get(share.getClientId()).name(), answer);
    }

    private ShareView view(ProfileShare share) {
        boolean unavailable = share.getStatus() == ProfileShare.Status.REQUESTED && !answerable(share);
        return new ShareView(share.getId(), share.getClientId(), companies.get(share.getClientId()).name(),
                share.getStatus(), unavailable, share.getCreatedAt(), share.getExpiresAt(), share.getAnsweredAt(),
                share.getWithdrawnAt(), share.getDeliveredAt() != null, share.getPresentation());
    }

    private static ApiException linkExpired() {
        return ApiException.notFound("link.expired", "Ce lien n'est plus valable");
    }

    private static String blankToNull(String text) {
        return Objects.requireNonNullElse(text, "").isBlank() ? null : text.strip();
    }
}

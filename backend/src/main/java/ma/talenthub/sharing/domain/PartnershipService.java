package ma.talenthub.sharing.domain;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.AgencyClientDeleting;
import ma.talenthub.identity.AgencyClients;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Un cabinet invite son client ; le client accepte, refuse ou met fin au lien. */
@Service
@Transactional
public class PartnershipService {

    public enum Side {
        AGENCY,
        CLIENT
    }

    /**
     * @param contactId   pour le cabinet, l'entrée de son carnet ; {@code null} côté client
     * @param partnerName l'autre entreprise
     */
    public record View(UUID id, Side side, UUID contactId, UUID partnerId, String partnerName, String partnerSlug,
            Partnership.Status status, Instant updatedAt) {
    }

    private final PartnershipRepository partnerships;
    private final ProfileShareRepository shares;
    private final ReceivedProfileService received;
    private final CompanyDirectory companies;
    private final AgencyClients contacts;
    private final SharingNotifier notifier;
    private final AuditTrail audit;
    private final Clock clock;

    PartnershipService(PartnershipRepository partnerships, ProfileShareRepository shares,
            ReceivedProfileService received, CompanyDirectory companies, AgencyClients contacts,
            SharingNotifier notifier, AuditTrail audit, Clock clock) {
        this.partnerships = partnerships;
        this.shares = shares;
        this.received = received;
        this.companies = companies;
        this.contacts = contacts;
        this.notifier = notifier;
        this.audit = audit;
        this.clock = clock;
    }

    /** @param receives l'entreprise est (ou a été invitée à être) le client d'un cabinet */
    public record Summary(long invitations, long newProfiles, boolean receives) {
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        UUID me = TenantContext.require();
        long invitations = partnerships.countByClientIdAndStatus(me, Partnership.Status.INVITED);
        long waiting = received.waiting();
        boolean receives = invitations > 0 || waiting > 0
                || partnerships.existsByClientIdAndStatus(me, Partnership.Status.ACTIVE)
                || partnerships.existsByClientIdAndStatus(me, Partnership.Status.ENDED);
        return new Summary(invitations, waiting, receives);
    }

    @Transactional(readOnly = true)
    public List<View> list() {
        UUID me = TenantContext.require();
        return partnerships.findAllByOrderByCreatedAtDesc().stream().map(p -> view(p, me)).toList();
    }

    /** @param address adresse du site carrière du client, ou son identifiant */
    public View invite(UUID contactId, String address, CurrentUser user) {
        CompanyView agency = companies.get(TenantContext.require());
        if (agency.type() != CompanyType.AGENCY) {
            throw ApiException.forbidden("client.not_agency", "Réservé aux cabinets de recrutement");
        }
        if (!contacts.names(List.of(contactId)).containsKey(contactId)) {
            throw ApiException.notFound("client.not_found", "Client introuvable");
        }
        CompanyView client = find(address)
                .filter(c -> c.type() == CompanyType.EMPLOYER && !c.id().equals(agency.id()))
                .orElseThrow(() -> ApiException.badRequest("sharing.client_unknown",
                        "Aucune entreprise cliente n'a de site carrière à cette adresse"));
        if (partnerships.existsByAgencyIdAndClientIdAndStatusIn(agency.id(), client.id(), Partnership.Status.OPEN)
                || partnerships.existsByAgencyIdAndContactIdAndStatusIn(agency.id(), contactId,
                        Partnership.Status.OPEN)) {
            throw ApiException.conflict("sharing.already_linked", "Une invitation est déjà en cours ou acceptée");
        }
        Partnership partnership = partnerships.saveAndFlush(
                new Partnership(agency.id(), client.id(), contactId, clock.instant()));
        audit.record("sharing.partner_invited", "company", client.id());
        notifier.partnershipInvited(client.id(), agency.name(), user);
        return view(partnership, agency.id());
    }

    public View accept(UUID id) {
        return answer(id, Partnership.Status.ACTIVE, "sharing.partner_accepted");
    }

    public View decline(UUID id) {
        return answer(id, Partnership.Status.DECLINED, "sharing.partner_declined");
    }

    /** L'une ou l'autre partie ; les demandes en attente du cabinet tombent. */
    public View end(UUID id) {
        UUID me = TenantContext.require();
        Partnership partnership = require(id);
        if (!Partnership.Status.OPEN.contains(partnership.getStatus())) {
            throw ApiException.conflict("sharing.not_open", "Ce lien est déjà fermé");
        }
        partnership.move(Partnership.Status.ENDED, clock.instant());
        if (partnership.getAgencyId().equals(me)) {
            shares.findByPartnershipIdAndStatus(id, ProfileShare.Status.REQUESTED)
                    .forEach(share -> share.cancel(clock.instant()));
        }
        audit.record("sharing.partner_ended", "company", partner(partnership, me));
        return view(partnership, me);
    }

    @EventListener
    void on(AgencyClientDeleting event) {
        if (partnerships.existsByContactId(event.clientId())) {
            throw ApiException.conflict("client.in_use", "Des offres ou un compte sont rattachés à ce client");
        }
    }

    private View answer(UUID id, Partnership.Status next, String action) {
        UUID me = TenantContext.require();
        Partnership partnership = require(id);
        if (!partnership.getClientId().equals(me)) {
            throw ApiException.notFound("sharing.partnership_not_found", "Invitation introuvable");
        }
        if (partnership.getStatus() != Partnership.Status.INVITED) {
            throw ApiException.conflict("sharing.already_answered", "Cette invitation a déjà reçu une réponse");
        }
        partnership.move(next, clock.instant());
        audit.record(action, "company", partnership.getAgencyId());
        return view(partnership, me);
    }

    Partnership require(UUID id) {
        return partnerships.findById(id)
                .orElseThrow(() -> ApiException.notFound("sharing.partnership_not_found", "Invitation introuvable"));
    }

    private Optional<CompanyView> find(String address) {
        String value = address.strip();
        if (value.contains("://")) {
            URI uri = URI.create(value.replace(" ", "%20"));
            String path = uri.getPath() == null ? "" : uri.getPath().replaceAll("^/+|/+$", "");
            if (path.isEmpty()) {
                return uri.getHost() == null ? Optional.empty() : companies.findByCareerDomain(uri.getHost());
            }
            value = path.split("/")[0];
        }
        String key = value.toLowerCase(Locale.ROOT);
        return companies.findBySlug(key).or(() -> companies.findByCareerDomain(key));
    }

    private View view(Partnership partnership, UUID me) {
        boolean agency = partnership.getAgencyId().equals(me);
        CompanyView partner = companies.get(partner(partnership, me));
        return new View(partnership.getId(), agency ? Side.AGENCY : Side.CLIENT,
                agency ? partnership.getContactId() : null, partner.id(), partner.name(), partner.slug(),
                partnership.getStatus(), partnership.getUpdatedAt());
    }

    private static UUID partner(Partnership partnership, UUID me) {
        return partnership.getAgencyId().equals(me) ? partnership.getClientId() : partnership.getAgencyId();
    }
}

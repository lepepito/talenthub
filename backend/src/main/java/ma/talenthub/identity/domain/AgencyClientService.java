package ma.talenthub.identity.domain;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import ma.talenthub.identity.AgencyClientDeleting;
import ma.talenthub.identity.AgencyClients;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AgencyClientService implements AgencyClients {

    public record ClientView(UUID id, String name) {
    }

    private final AgencyClientRepository clients;
    private final CompanyDirectory companies;
    private final ApplicationEventPublisher events;
    private final AuditTrail audit;

    AgencyClientService(AgencyClientRepository clients, CompanyDirectory companies, ApplicationEventPublisher events,
            AuditTrail audit) {
        this.clients = clients;
        this.companies = companies;
        this.events = events;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ClientView> list() {
        requireAgency();
        return clients.findAllByOrderByNameAsc().stream().map(AgencyClientService::view).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> names(Collection<UUID> ids) {
        return clients.findAllById(ids).stream()
                .collect(Collectors.toMap(AgencyClient::getId, AgencyClient::getName));
    }

    public ClientView create(String name) {
        requireAgency();
        String clean = name.strip();
        requireFree(clean);
        AgencyClient client = clients.save(new AgencyClient(clean));
        audit.record("client.created", "agency_client", client.getId());
        return view(client);
    }

    public ClientView rename(UUID id, String name) {
        requireAgency();
        AgencyClient client = require(id);
        String clean = name.strip();
        if (!client.getName().equalsIgnoreCase(clean)) {
            requireFree(clean);
        }
        client.rename(clean);
        return view(client);
    }

    /** Seulement un client sans offre ni compte relié : les modules concernés s'y opposent sinon. */
    public void delete(UUID id) {
        requireAgency();
        AgencyClient client = require(id);
        events.publishEvent(new AgencyClientDeleting(id));
        clients.delete(client);
        audit.record("client.deleted", "agency_client", id);
    }

    private void requireAgency() {
        if (companies.get(TenantContext.require()).type() != CompanyType.AGENCY) {
            throw ApiException.forbidden("client.not_agency", "Réservé aux cabinets de recrutement");
        }
    }

    private void requireFree(String name) {
        if (clients.existsByNameIgnoreCase(name)) {
            throw ApiException.conflict("client.name_taken", "Un client porte déjà ce nom");
        }
    }

    private AgencyClient require(UUID id) {
        return clients.findById(id)
                .orElseThrow(() -> ApiException.notFound("client.not_found", "Client introuvable"));
    }

    private static ClientView view(AgencyClient client) {
        return new ClientView(client.getId(), client.getName());
    }
}

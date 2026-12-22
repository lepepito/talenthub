package ma.talenthub.identity.domain;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CompanyService implements CompanyDirectory {

    public record UpdateCompany(String name, String defaultLocale, String timezone, String brandColor,
            String careerDomain, String careerIntro, int retentionMonths) {
    }

    private final CompanyRepository companies;
    private final AuditTrail audit;

    CompanyService(CompanyRepository companies, AuditTrail audit) {
        this.companies = companies;
        this.audit = audit;
    }

    @Override
    @Transactional(readOnly = true)
    public CompanyView get(UUID id) {
        return companies.findById(id).map(Company::toView)
                .orElseThrow(() -> ApiException.notFound("company.not_found", "Entreprise introuvable"));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompanyView> findBySlug(String slug) {
        return companies.findBySlug(slug).map(Company::toView).filter(c -> c.type() != CompanyType.PLATFORM);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CompanyView> findByCareerDomain(String domain) {
        return companies.findByCareerDomain(domain.toLowerCase(Locale.ROOT)).map(Company::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> allCompanyIds() {
        return companies.findClientIds();
    }

    @Transactional(readOnly = true)
    public List<CompanyView> clients() {
        return companies.findByTypeNotOrderByName(CompanyType.PLATFORM).stream().map(Company::toView).toList();
    }

    public CompanyView update(UpdateCompany command) {
        Company company = companies.findById(TenantContext.require()).orElseThrow();
        try {
            ZoneId.of(command.timezone());
        } catch (DateTimeException e) {
            throw ApiException.badRequest("company.invalid_timezone", "Fuseau horaire inconnu");
        }
        String domain = command.careerDomain() == null || command.careerDomain().isBlank()
                ? null
                : command.careerDomain().strip().toLowerCase(Locale.ROOT);
        if (domain != null && companies.existsByCareerDomainAndIdNot(domain, company.getId())) {
            throw ApiException.conflict("company.domain_taken", "Ce domaine est déjà utilisé");
        }
        company.update(command.name().strip(), command.defaultLocale(), command.timezone(), command.brandColor(),
                domain, command.careerIntro(), command.retentionMonths());
        audit.record("company.updated", "company", company.getId(),
                Map.of("retentionMonths", command.retentionMonths()));
        return company.toView();
    }
}

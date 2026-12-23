package ma.talenthub.identity.domain;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.storage.FileStorage;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CompanyService implements CompanyDirectory {

    public record UpdateCompany(String name, String defaultLocale, String timezone, String brandColor,
            String careerDomain, String careerIntro, int retentionMonths, List<String> careerLocales,
            Map<String, String> careerTranslations, Boolean equityQuestionnaire) {
    }

    private final CompanyRepository companies;
    private final FileStorage storage;
    private final AuditTrail audit;

    CompanyService(CompanyRepository companies, FileStorage storage, AuditTrail audit) {
        this.companies = companies;
        this.storage = storage;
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
    public Optional<byte[]> logo() {
        return companies.findById(TenantContext.require())
                .map(Company::getLogoKey)
                .map(storage::get);
    }

    public CompanyView replaceLogo(Uploads.Upload upload) {
        Company company = companies.findById(TenantContext.require()).orElseThrow();
        String previous = company.getLogoKey();
        String key = FileStorage.keyFor("logos", Ids.next());
        storage.put(key, upload.content());
        company.setLogo(key, upload.type().mimeType());
        if (previous != null) {
            storage.delete(previous);
        }
        audit.record("company.logo_updated", "company", company.getId());
        companies.flush();
        return company.toView();
    }

    public CompanyView removeLogo() {
        Company company = companies.findById(TenantContext.require()).orElseThrow();
        if (company.getLogoKey() != null) {
            storage.delete(company.getLogoKey());
            company.setLogo(null, null);
            audit.record("company.logo_removed", "company", company.getId());
            companies.flush();
        }
        return company.toView();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> allCompanyIds() {
        return companies.findClientIds();
    }

    @Override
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
        List<String> locales = command.careerLocales() == null
                ? List.of()
                : command.careerLocales().stream().distinct().toList();
        if (!locales.isEmpty() && !locales.contains(command.defaultLocale())) {
            throw ApiException.badRequest("company.default_locale_missing",
                    "La langue par défaut doit figurer parmi les langues du site carrière");
        }
        Map<String, String> translations = new LinkedHashMap<>();
        if (command.careerTranslations() != null) {
            command.careerTranslations().forEach((locale, text) -> {
                if (text != null && !text.isBlank()) {
                    translations.put(locale, text.strip());
                }
            });
        }
        company.update(command.name().strip(), command.defaultLocale(), command.timezone(), command.brandColor(),
                domain, command.careerIntro(), command.retentionMonths(), locales, translations,
                command.equityQuestionnaire() == null
                        ? company.toView().equityQuestionnaire()
                        : command.equityQuestionnaire());
        companies.flush();
        audit.record("company.updated", "company", company.getId(),
                Map.of("retentionMonths", command.retentionMonths(),
                        "equityQuestionnaire", company.toView().equityQuestionnaire()));
        return company.toView();
    }
}

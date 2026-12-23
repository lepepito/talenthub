package ma.talenthub.offers.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.domain.OfferService;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Données publiques du site carrière d'une entreprise, lues sans compte. */
@RestController
@Profile("api")
@RequestMapping("/api/v1/public/companies")
@Tag(name = "Site carrière")
class PublicCareersController {

    record PublicCompany(String name, String slug, String brandColor, String intro, String defaultLocale,
            List<String> locales, String logoUrl, String careerDomain, int retentionMonths,
            boolean equityQuestionnaire) {
    }

    private final CompanyDirectory companies;
    private final OfferService offers;
    private final TenantScope tenantScope;
    private final Quotas quotas;

    PublicCareersController(CompanyDirectory companies, OfferService offers, TenantScope tenantScope, Quotas quotas) {
        this.companies = companies;
        this.offers = offers;
        this.tenantScope = tenantScope;
        this.quotas = quotas;
    }

    @GetMapping("/{company}")
    PublicCompany company(@PathVariable("company") String slug, @RequestParam(required = false) String lang) {
        return describe(require(slug), lang);
    }

    @GetMapping("/by-domain")
    PublicCompany byDomain(@RequestParam String domain, @RequestParam(required = false) String lang) {
        return describe(companies.findByCareerDomain(domain).orElseThrow(PublicCareersController::unknownCompany),
                lang);
    }

    /** L'adresse porte la version de l'entreprise : le navigateur peut garder l'image longtemps. */
    @GetMapping("/{company}/logo")
    ResponseEntity<byte[]> logo(@PathVariable("company") String slug) {
        CompanyView company = require(slug);
        byte[] image = tenantScope.execute(company.id(), companies::logo)
                .orElseThrow(() -> ApiException.notFound("company.no_logo", "Pas de logo"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(company.logoType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .body(image);
    }

    @GetMapping("/{company}/offers")
    List<PublicOffers.Summary> offers(@PathVariable("company") String slug,
            @RequestParam(required = false) String lang) {
        CompanyView company = require(slug);
        return tenantScope.execute(company.id(),
                () -> offers.openOffers().stream().map(o -> PublicOffers.summary(o, lang)).toList());
    }

    @GetMapping("/{company}/offers/{offer}")
    PublicOffers.Detail offer(@PathVariable("company") String slug, @PathVariable("offer") String offerSlug,
            @RequestParam(required = false) String lang) {
        CompanyView company = require(slug);
        return tenantScope.execute(company.id(), () -> offers.findOpen(offerSlug)
                .map(o -> PublicOffers.detail(o, lang, quotas.acceptingApplications()))
                .orElseThrow(() -> ApiException.notFound("offer.not_found", "Offre introuvable ou clôturée")));
    }

    /** Langues choisies par l'entreprise ; à défaut, la sienne puis celles des offres ouvertes. */
    private PublicCompany describe(CompanyView company, String lang) {
        Set<String> locales = new LinkedHashSet<>(company.careerLocales());
        if (locales.isEmpty()) {
            locales.add(company.defaultLocale());
            tenantScope.execute(company.id(), () -> offers.openOffers().stream()
                    .flatMap(o -> offerLanguages(o).stream())
                    .toList())
                    .forEach(locales::add);
        }
        String intro = lang == null || lang.equals(company.defaultLocale())
                ? company.careerIntro()
                : company.careerTranslations().getOrDefault(lang, company.careerIntro());
        String logoUrl = company.hasLogo()
                ? "/api/v1/public/companies/" + company.slug() + "/logo?v=" + company.version()
                : null;
        return new PublicCompany(company.name(), company.slug(), company.brandColor(), intro, company.defaultLocale(),
                List.copyOf(locales), logoUrl, company.careerDomain(), company.retentionMonths(),
                company.equityQuestionnaire());
    }

    private static List<String> offerLanguages(OfferView offer) {
        return Stream.concat(Stream.of(offer.language()), offer.translations().keySet().stream()).toList();
    }

    private CompanyView require(String slug) {
        return companies.findBySlug(slug).orElseThrow(PublicCareersController::unknownCompany);
    }

    private static ApiException unknownCompany() {
        return ApiException.notFound("company.not_found", "Entreprise introuvable");
    }
}

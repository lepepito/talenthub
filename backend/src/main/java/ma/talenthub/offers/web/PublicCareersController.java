package ma.talenthub.offers.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.domain.OfferService;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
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
            List<String> locales) {
    }

    private final CompanyDirectory companies;
    private final OfferService offers;
    private final TenantScope tenantScope;

    PublicCareersController(CompanyDirectory companies, OfferService offers, TenantScope tenantScope) {
        this.companies = companies;
        this.offers = offers;
        this.tenantScope = tenantScope;
    }

    @GetMapping("/{company}")
    PublicCompany company(@PathVariable("company") String slug) {
        return describe(require(slug));
    }

    @GetMapping("/by-domain")
    PublicCompany byDomain(@RequestParam String domain) {
        return describe(companies.findByCareerDomain(domain).orElseThrow(PublicCareersController::unknownCompany));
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
                .map(o -> PublicOffers.detail(o, lang))
                .orElseThrow(() -> ApiException.notFound("offer.not_found", "Offre introuvable ou clôturée")));
    }

    /** Langues proposées : celle de l'entreprise, puis celles des offres ouvertes. */
    private PublicCompany describe(CompanyView company) {
        Set<String> locales = new LinkedHashSet<>(List.of(company.defaultLocale()));
        tenantScope.execute(company.id(), () -> offers.openOffers().stream()
                .flatMap(o -> offerLanguages(o).stream())
                .toList())
                .forEach(locales::add);
        return new PublicCompany(company.name(), company.slug(), company.brandColor(), company.careerIntro(),
                company.defaultLocale(), List.copyOf(locales));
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

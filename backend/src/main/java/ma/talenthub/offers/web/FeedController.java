package ma.talenthub.offers.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.offers.domain.OfferService;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.quota.Quotas;
import ma.talenthub.shared.tenant.TenantScope;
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

/**
 * Flux des offres ouvertes pour les sites d'emploi et agrégateurs (A4). Le paramètre {@code source}
 * est recopié dans les liens de candidature : chaque canal est ainsi reconnu à l'arrivée.
 */
@RestController
@Profile("api")
@RequestMapping("/api/v1/public/companies/{company}")
@Tag(name = "Site carrière")
class FeedController {

    private static final Pattern SOURCE = Pattern.compile("[a-z0-9-]{1,40}");

    private static final CacheControl CACHE = CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic();

    record FeedCompany(String name, String url) {
    }

    record FeedOffer(String reference, String url, PublicOffers.Detail details) {
    }

    record Feed(FeedCompany company, Instant generatedAt, List<FeedOffer> offers) {
    }

    private final CompanyDirectory companies;
    private final OfferService offers;
    private final TenantScope tenantScope;
    private final Quotas quotas;
    private final UrlProperties urls;
    private final Clock clock;

    FeedController(CompanyDirectory companies, OfferService offers, TenantScope tenantScope, Quotas quotas,
            UrlProperties urls, Clock clock) {
        this.companies = companies;
        this.offers = offers;
        this.tenantScope = tenantScope;
        this.quotas = quotas;
        this.urls = urls;
        this.clock = clock;
    }

    @GetMapping(path = "/feed.json", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Feed> json(@PathVariable("company") String slug, @RequestParam(required = false) String source,
            @RequestParam(required = false) String lang) {
        return ResponseEntity.ok().cacheControl(CACHE).body(feed(slug, source, lang));
    }

    @GetMapping(path = "/feed.xml", produces = "application/xml;charset=UTF-8")
    ResponseEntity<String> xml(@PathVariable("company") String slug, @RequestParam(required = false) String source,
            @RequestParam(required = false) String lang) {
        return ResponseEntity.ok().cacheControl(CACHE).body(FeedXml.write(feed(slug, source, lang)));
    }

    private Feed feed(String slug, String source, String lang) {
        if (source != null && !SOURCE.matcher(source).matches()) {
            throw ApiException.badRequest("feed.source", "Source : lettres minuscules, chiffres et tirets");
        }
        CompanyView company = companies.findBySlug(slug)
                .orElseThrow(() -> ApiException.notFound("company.not_found", "Entreprise introuvable"));
        String site = company.careerDomain() != null ? "https://" + company.careerDomain()
                : urls.careers() + "/" + company.slug();
        String suffix = source == null ? "" : "?source=" + source;
        List<FeedOffer> open = tenantScope.execute(company.id(), () -> {
            boolean accepting = quotas.acceptingApplications();
            return offers.openOffers().stream()
                    .map(o -> new FeedOffer(o.id().toString(), site + "/offres/" + o.slug() + suffix,
                            PublicOffers.detail(o, lang, accepting)))
                    .toList();
        });
        return new Feed(new FeedCompany(company.name(), site), clock.instant(), open);
    }
}

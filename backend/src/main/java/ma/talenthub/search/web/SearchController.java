package ma.talenthub.search.web;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.Availability;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.search.CandidateSearch;
import ma.talenthub.search.CandidateSearch.ExperienceBand;
import ma.talenthub.search.SearchResult;
import ma.talenthub.search.domain.SearchService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** CVthèque : réservée aux recruteurs, qui voient toutes les offres de l'entreprise. */
@RestController
@RequestMapping("/api/v1/search")
@Profile("api")
@PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
class SearchController {

    private final SearchService search;

    SearchController(SearchService search) {
        this.search = search;
    }

    @GetMapping("/candidates")
    SearchResult candidates(@RequestParam(defaultValue = "") @Size(max = 200) String q,
            @RequestParam(required = false) @Size(max = 20) List<String> skill,
            @RequestParam(required = false) @Size(max = 30) List<String> city,
            @RequestParam(required = false) List<Availability> availability,
            @RequestParam(required = false) List<ExperienceBand> experience,
            @RequestParam(required = false) List<EducationLevel> education,
            @RequestParam(required = false) @Size(max = 10) List<String> language,
            @RequestParam(required = false) @Size(max = 20) List<String> tag,
            @RequestParam(required = false) @Size(max = 20) List<UUID> pool,
            @RequestParam(defaultValue = "0") @Min(0) @Max(499) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return search.search(new CandidateSearch(q, orEmpty(skill), orEmpty(city), orEmpty(availability),
                orEmpty(experience), orEmpty(education), orEmpty(language), orEmpty(tag), orEmpty(pool), page, size));
    }

    /** Reconstruit l'index, par exemple après une panne du moteur de recherche. */
    @PostMapping("/reindex")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    void reindex() {
        search.reindex();
    }

    private static <T> List<T> orEmpty(List<T> values) {
        return values == null ? List.of() : values;
    }
}

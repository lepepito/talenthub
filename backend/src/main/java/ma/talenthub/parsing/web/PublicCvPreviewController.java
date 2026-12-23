package ma.talenthub.parsing.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.domain.CvPreviewService;
import ma.talenthub.shared.ratelimit.RateLimitProperties;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.upload.DocumentType;
import ma.talenthub.shared.upload.Uploads;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Pré-remplissage du formulaire public à partir du CV choisi, sans compte et sans trace. */
@RestController
@Profile("api")
@Tag(name = "Site carrière")
class PublicCvPreviewController {

    /** Seuls les champs du formulaire : rien d'autre ne sort du CV. */
    record Preview(String firstName, String lastName, String email, String phone, String city) {
    }

    private final CompanyDirectory companies;
    private final CvPreviewService previews;
    private final Uploads uploads;
    private final RateLimiter limiter;
    private final RateLimitProperties limits;

    PublicCvPreviewController(CompanyDirectory companies, CvPreviewService previews, Uploads uploads,
            RateLimiter limiter, RateLimitProperties limits) {
        this.companies = companies;
        this.previews = previews;
        this.uploads = uploads;
        this.limiter = limiter;
        this.limits = limits;
    }

    @PostMapping(path = "/api/v1/public/companies/{company}/cv-preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Preview preview(@PathVariable("company") String slug, @RequestPart("cv") MultipartFile cv,
            HttpServletRequest http) {
        limiter.require("cv-preview:ip:" + http.getRemoteAddr(), limits.cvPreviewsPerIpPerHour(), Duration.ofHours(1));
        if (companies.findBySlug(slug).isEmpty()) {
            throw ApiException.notFound("company.not_found", "Entreprise introuvable");
        }
        CvProfile profile = previews.read(uploads.check(cv, DocumentType.CV_TYPES));
        return new Preview(profile.firstName(), profile.lastName(), profile.email(), profile.phone(), profile.city());
    }
}

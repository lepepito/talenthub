package ma.talenthub.applications.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import ma.talenthub.applications.AutoAdvance;
import ma.talenthub.applications.StageKind;
import ma.talenthub.applications.domain.PipelineService;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.security.Role;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Pipeline")
class PipelineController {

    record Stage(UUID id, @NotBlank @Size(max = 60) String name, @NotNull StageKind kind,
            @Size(max = 80) String emailTemplate, AutoAdvance autoAdvance, UUID assessmentId) {
    }

    record Stages(@NotEmpty @Size(max = 12) List<@Valid @NotNull Stage> stages) {
    }

    private final PipelineService pipeline;
    private final OfferCatalog offers;

    PipelineController(PipelineService pipeline, OfferCatalog offers) {
        this.pipeline = pipeline;
        this.offers = offers;
    }

    @GetMapping("/offers/{offerId}/pipeline")
    List<PipelineService.StageView> get(@PathVariable UUID offerId, CurrentUser current) {
        OfferView offer = offers.get(offerId);
        if (current.role() == Role.HIRING_MANAGER && !current.userId().equals(offer.managerId())) {
            throw ApiException.notFound("offer.not_found", "Offre introuvable");
        }
        return pipeline.pipeline(offerId);
    }

    @PutMapping("/offers/{offerId}/pipeline")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    List<PipelineService.StageView> replace(@PathVariable UUID offerId, @Valid @RequestBody Stages request) {
        offers.get(offerId);
        return pipeline.replace(offerId, inputs(request));
    }

    @GetMapping("/pipeline-template")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    List<PipelineService.StageView> template() {
        return pipeline.template();
    }

    @PutMapping("/pipeline-template")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    List<PipelineService.StageView> replaceTemplate(@Valid @RequestBody Stages request) {
        return pipeline.replaceTemplate(inputs(request));
    }

    private static List<PipelineService.StageInput> inputs(Stages request) {
        return request.stages().stream()
                .map(s -> new PipelineService.StageInput(s.id(), s.name(), s.kind(), s.emailTemplate(),
                        s.autoAdvance(), s.assessmentId()))
                .toList();
    }
}

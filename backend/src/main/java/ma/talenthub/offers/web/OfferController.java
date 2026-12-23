package ma.talenthub.offers.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import ma.talenthub.offers.OfferStatus;
import ma.talenthub.offers.OfferView;
import ma.talenthub.offers.domain.OfferData;
import ma.talenthub.offers.domain.OfferService;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.PageResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1/offers")
@Tag(name = "Offres")
class OfferController {

    private static final String WRITE = "hasAnyRole('COMPANY_ADMIN', 'RECRUITER')";

    private final OfferService offers;

    OfferController(OfferService offers) {
        this.offers = offers;
    }

    @GetMapping
    PageResponse<OfferView> list(@RequestParam(required = false) OfferStatus status,
            @RequestParam(required = false) String q, @RequestParam(required = false) UUID client,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, CurrentUser current) {
        return offers.page(status, q, client, page, size, current);
    }

    @GetMapping("/{id}")
    OfferView get(@PathVariable UUID id, CurrentUser current) {
        return offers.view(id, current);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(WRITE)
    OfferView create(@Valid @RequestBody OfferData data, CurrentUser current) {
        return offers.create(data, current);
    }

    @PutMapping("/{id}")
    @PreAuthorize(WRITE)
    OfferView update(@PathVariable UUID id, @Valid @RequestBody OfferData data) {
        return offers.update(id, data);
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize(WRITE)
    OfferView publish(@PathVariable UUID id) {
        return offers.publish(id);
    }

    @PostMapping("/{id}/close")
    @PreAuthorize(WRITE)
    OfferView close(@PathVariable UUID id) {
        return offers.close(id);
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize(WRITE)
    OfferView archive(@PathVariable UUID id) {
        return offers.archive(id);
    }

    @PostMapping("/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(WRITE)
    OfferView duplicate(@PathVariable UUID id, CurrentUser current) {
        return offers.duplicate(id, current);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize(WRITE)
    void delete(@PathVariable UUID id) {
        offers.delete(id);
    }
}

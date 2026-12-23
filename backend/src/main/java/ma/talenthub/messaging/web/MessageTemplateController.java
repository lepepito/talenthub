package ma.talenthub.messaging.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import ma.talenthub.messaging.domain.MessagingService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1/message-templates")
@Tag(name = "Modèles de messages")
class MessageTemplateController {

    record TemplateRequest(@NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 200) String subject,
            @NotBlank @Size(max = 10000) String body) {
    }

    record NewTemplateRequest(@NotBlank @Pattern(regexp = "fr|ar|en") String locale,
            @NotBlank @Size(max = 120) String name, @NotBlank @Size(max = 200) String subject,
            @NotBlank @Size(max = 10000) String body) {
    }

    record PreviewRequest(@NotBlank @Size(max = 200) String subject, @NotBlank @Size(max = 10000) String body) {
    }

    private final MessagingService messaging;

    MessageTemplateController(MessagingService messaging) {
        this.messaging = messaging;
    }

    @GetMapping
    List<MessagingService.TemplateDefinition> list() {
        return messaging.templates();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    MessagingService.TemplateDefinition create(@Valid @RequestBody NewTemplateRequest request) {
        return messaging.createTemplate(request.locale(), request.name(), request.subject(), request.body());
    }

    @PutMapping("/{key}/{locale}")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    MessagingService.TemplateDefinition save(@PathVariable String key, @PathVariable String locale,
            @Valid @RequestBody TemplateRequest request) {
        requireLocale(locale);
        return messaging.saveTemplate(key, locale, request.name(), request.subject(), request.body());
    }

    @DeleteMapping("/{key}/{locale}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    void delete(@PathVariable String key, @PathVariable String locale) {
        messaging.deleteTemplate(key, locale);
    }

    @PostMapping("/preview")
    MessagingService.Preview preview(@Valid @RequestBody PreviewRequest request) {
        return messaging.preview(request.subject(), request.body());
    }

    private static void requireLocale(String locale) {
        if (!List.of("fr", "ar", "en").contains(locale)) {
            throw ma.talenthub.shared.web.ApiException.badRequest("validation.failed", "Langue inconnue");
        }
    }
}

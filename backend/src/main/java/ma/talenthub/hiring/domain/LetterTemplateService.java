package ma.talenthub.hiring.domain;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.hiring.domain.Hiring.TemplateInput;
import ma.talenthub.hiring.domain.Hiring.TemplateView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.text.Placeholders;
import ma.talenthub.shared.web.ApiException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Modèles de lettre d'offre : ceux de la plateforme, et ceux que l'entreprise écrit. */
@Service
@Transactional
public class LetterTemplateService {

    static final Set<String> VARIABLES = Set.of("candidate.firstName", "candidate.lastName", "offer.title",
            "company.name", "contract", "startDate", "salary", "trialPeriod", "location", "respondBy",
            "signatory.name", "signatory.role", "today");

    private static final Map<String, String> BUILT_IN_NAMES =
            Map.of("fr", "Modèle TalentHub", "en", "TalentHub template", "ar", "نموذج TalentHub");

    private final LetterTemplateRepository templates;
    private final AuditTrail audit;

    LetterTemplateService(LetterTemplateRepository templates, AuditTrail audit) {
        this.templates = templates;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<TemplateView> list() {
        List<TemplateView> all = new ArrayList<>();
        Stream.of("fr", "ar", "en")
                .forEach(locale -> all.add(
                        new TemplateView(null, BUILT_IN_NAMES.get(locale), locale, builtIn(locale))));
        templates.findAllByOrderByLocaleAscNameAsc().forEach(t -> all.add(view(t)));
        return all;
    }

    public TemplateView create(TemplateInput input) {
        check(input, new UUID(0, 0));
        LetterTemplate template = templates.saveAndFlush(
                new LetterTemplate(input.name().strip(), input.locale(), input.body().strip()));
        audit.record("letter.template_saved", "letter_template", template.getId());
        return view(template);
    }

    public TemplateView update(UUID id, TemplateInput input) {
        LetterTemplate template = require(id);
        check(input, id);
        template.update(input.name().strip(), input.locale(), input.body().strip());
        templates.flush();
        audit.record("letter.template_saved", "letter_template", id);
        return view(template);
    }

    public void delete(UUID id) {
        templates.delete(require(id));
        audit.record("letter.template_deleted", "letter_template", id);
    }

    /** Le texte du modèle choisi, ou du modèle fourni dans cette langue. */
    @Transactional(readOnly = true)
    public String body(UUID templateId, String locale) {
        return templateId == null ? builtIn(locale) : require(templateId).getBody();
    }

    private LetterTemplate require(UUID id) {
        return templates.findById(id)
                .orElseThrow(() -> ApiException.notFound("letter.template_not_found", "Modèle introuvable"));
    }

    private void check(TemplateInput input, UUID id) {
        List<String> unknown = Placeholders.used(input.body()).stream().filter(v -> !VARIABLES.contains(v)).toList();
        if (!unknown.isEmpty()) {
            throw ApiException.badRequest("letter.unknown_variable",
                    "Variables inconnues : " + String.join(", ", unknown));
        }
        if (templates.existsByLocaleAndNameIgnoreCaseAndIdNot(input.locale(), input.name().strip(), id)) {
            throw ApiException.conflict("letter.template_exists", "Un modèle porte déjà ce nom");
        }
    }

    private static TemplateView view(LetterTemplate template) {
        return new TemplateView(template.getId(), template.getName(), template.getLocale(), template.getBody());
    }

    private static String builtIn(String locale) {
        try (var in = new ClassPathResource("letters/" + HiringNotifier.language(locale) + ".txt").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n").strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

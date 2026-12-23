package ma.talenthub.messaging.domain;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MessagingService implements Messaging {

    static final String SEND_JOB = "email.send";

    public record TemplateDefinition(String key, String locale, String name, String subject, String body,
            boolean system, boolean customized) {
    }

    public record Preview(String subject, String body, List<String> unknownVariables) {
    }

    private final MessageRepository messages;
    private final MessageTemplateRepository templates;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final JobQueue jobs;
    private final AuditTrail audit;

    MessagingService(MessageRepository messages, MessageTemplateRepository templates, CompanyDirectory companies,
            UserDirectory users, JobQueue jobs, AuditTrail audit) {
        this.messages = messages;
        this.templates = templates;
        this.companies = companies;
        this.users = users;
        this.jobs = jobs;
        this.audit = audit;
    }

    @Override
    public UUID sendTemplate(String templateKey, Envelope envelope) {
        DefaultTemplates.Template content = resolve(templateKey, envelope.locale());
        return queue(templateKey, content.subject(), content.body(), envelope);
    }

    @Override
    public UUID send(String subject, String body, Envelope envelope) {
        checkVariables(subject, body);
        return queue(null, subject, body, envelope);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageView> history(UUID applicationId) {
        return messages.findByApplicationIdOrderByCreatedAtDesc(applicationId).stream().map(Message::toView).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean templateExists(String templateKey) {
        return DefaultTemplates.KEYS.contains(templateKey) || templates.existsByTemplateKey(templateKey);
    }

    /** Modèles fournis (avec leurs réécritures) puis modèles personnalisés. */
    @Transactional(readOnly = true)
    public List<TemplateDefinition> templates() {
        Map<String, TemplateDefinition> result = new LinkedHashMap<>();
        for (String key : DefaultTemplates.KEYS) {
            for (String locale : DefaultTemplates.LOCALES) {
                var t = DefaultTemplates.find(key, locale).orElseThrow();
                result.put(key + "/" + locale,
                        new TemplateDefinition(key, locale, t.name(), t.subject(), t.body(), true, false));
            }
        }
        for (MessageTemplate t : templates.findAllByOrderByNameAscLocaleAsc()) {
            boolean system = DefaultTemplates.KEYS.contains(t.templateKey());
            result.put(t.templateKey() + "/" + t.locale(), new TemplateDefinition(t.templateKey(), t.locale(),
                    t.name(), t.subject(), t.body(), system, true));
        }
        return List.copyOf(result.values());
    }

    /** Réécrit un modèle fourni, ou modifie un modèle personnalisé existant. */
    public TemplateDefinition saveTemplate(String key, String locale, String name, String subject, String body) {
        MessageTemplate template = templates.findByTemplateKeyAndLocale(key, locale).orElse(null);
        if (template == null) {
            // Nouvelle langue : d'un modèle fourni, ou d'un modèle personnalisé qui existe déjà.
            if (!templateExists(key)) {
                throw ApiException.notFound("template.not_found", "Modèle introuvable");
            }
            template = new MessageTemplate(key, locale);
        }
        return write(template, name, subject, body);
    }

    public TemplateDefinition createTemplate(String locale, String name, String subject, String body) {
        String key = "custom-" + UUID.randomUUID().toString().substring(0, 8);
        return write(new MessageTemplate(key, locale), name, subject, body);
    }

    private TemplateDefinition write(MessageTemplate template, String name, String subject, String body) {
        checkVariables(subject, body);
        template.write(name.strip(), subject.strip(), body.strip());
        template = templates.save(template);
        audit.record("template.saved", "message_template", template.getId(),
                Map.of("key", template.templateKey(), "locale", template.locale()));
        return new TemplateDefinition(template.templateKey(), template.locale(), template.name(), template.subject(),
                template.body(), DefaultTemplates.KEYS.contains(template.templateKey()), true);
    }

    /** Supprime la réécriture (retour au modèle fourni) ou le modèle personnalisé. */
    public void deleteTemplate(String key, String locale) {
        MessageTemplate template = templates.findByTemplateKeyAndLocale(key, locale)
                .orElseThrow(() -> ApiException.notFound("template.not_found", "Modèle introuvable"));
        templates.delete(template);
        audit.record("template.deleted", "message_template", template.getId(), Map.of("key", key, "locale", locale));
    }

    @Transactional(readOnly = true)
    public Preview preview(String subject, String body) {
        List<String> unknown = TemplateRenderer.unknownVariables(subject + "\n" + body);
        CompanyView company = companies.get(TenantContext.require());
        Map<String, String> sample = Map.of("candidate.firstName", "Salma", "candidate.lastName", "Bennani",
                "offer.title", "Développeur Java", "company.name", company.name(), "stage.name", "Entretien",
                "trackingUrl", "https://carrieres.exemple.ma/suivi/…", "sender.name", "Recrutement");
        return new Preview(TemplateRenderer.render(subject, sample), TemplateRenderer.render(body, sample), unknown);
    }

    private UUID queue(String templateKey, String subject, String body, Envelope envelope) {
        Map<String, String> values = new HashMap<>(envelope.variables());
        values.put("company.name", companies.get(TenantContext.require()).name());
        if (envelope.sentBy() != null) {
            UserView sender = users.byIds(List.of(envelope.sentBy())).get(envelope.sentBy());
            values.put("sender.name", sender == null ? "" : sender.fullName());
        } else {
            values.putIfAbsent("sender.name", values.get("company.name"));
        }
        // L'objet tient sur une ligne : pas d'injection d'en-têtes par une variable.
        String renderedSubject = TemplateRenderer.render(subject, values).replaceAll("[\\r\\n]+", " ").strip();
        Message message = messages.save(new Message(envelope.applicationId(), envelope.candidateId(), templateKey,
                envelope.email(), envelope.name(), envelope.locale(),
                renderedSubject.length() > 250 ? renderedSubject.substring(0, 250) : renderedSubject,
                TemplateRenderer.render(body, values), envelope.sentBy()));
        jobs.enqueue(SEND_JOB, Map.of("messageId", message.getId().toString()));
        return message.getId();
    }

    private DefaultTemplates.Template resolve(String key, String locale) {
        String language = DefaultTemplates.LOCALES.contains(locale) ? locale : "fr";
        // Un modèle personnalisé n'a pas forcément toutes les langues : le français, puis l'anglais.
        Stream<String> languages = DefaultTemplates.KEYS.contains(key)
                ? Stream.of(language)
                : Stream.of(language, "fr", "en", "ar").distinct();
        return languages.flatMap(l -> templates.findByTemplateKeyAndLocale(key, l).stream())
                .findFirst()
                .map(t -> new DefaultTemplates.Template(t.name(), t.subject(), t.body()))
                .or(() -> DefaultTemplates.find(key, language))
                .orElseThrow(() -> ApiException.notFound("template.not_found", "Modèle introuvable"));
    }

    private static void checkVariables(String subject, String body) {
        List<String> unknown = TemplateRenderer.unknownVariables(subject + "\n" + body);
        if (!unknown.isEmpty()) {
            throw ApiException.badRequest("template.unknown_variable",
                    "Variables inconnues : " + String.join(", ", unknown));
        }
    }

    @Override
    @Transactional
    public void reassign(UUID fromCandidateId, UUID toCandidateId) {
        messages.findByCandidateId(fromCandidateId).forEach(m -> m.moveTo(toCandidateId));
    }
}

package ma.talenthub.messaging.domain;

import java.time.Clock;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageView;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.crypto.SecretBox;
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
    private final CandidateReplyRepository replies;
    private final MessageTemplateRepository templates;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final JobQueue jobs;
    private final AuditTrail audit;
    private final Clock clock;
    private final SecretBox secrets;

    MessagingService(MessageRepository messages, CandidateReplyRepository replies,
            MessageTemplateRepository templates, CompanyDirectory companies, UserDirectory users, JobQueue jobs,
            AuditTrail audit, Clock clock, SecretBox secrets) {
        this.messages = messages;
        this.replies = replies;
        this.templates = templates;
        this.companies = companies;
        this.users = users;
        this.jobs = jobs;
        this.audit = audit;
        this.clock = clock;
        this.secrets = secrets;
    }

    @Override
    public UUID sendTemplate(String templateKey, Envelope envelope) {
        return sendTemplate(templateKey, envelope, null);
    }

    @Override
    public UUID sendTemplate(String templateKey, Envelope envelope, Invitation invitation) {
        DefaultTemplates.Template content = resolve(templateKey, envelope.locale());
        return queue(templateKey, content.subject(), content.body(), envelope, invitation);
    }

    @Override
    public UUID sendConfidential(String templateKey, Envelope envelope, Set<String> confidential) {
        DefaultTemplates.Template content = resolve(templateKey, envelope.locale());
        Map<String, String> masked = new HashMap<>(envelope.variables());
        confidential.forEach(name -> masked.put(name, "••••••"));
        Envelope kept = new Envelope(envelope.email(), envelope.name(), envelope.locale(), envelope.applicationId(),
                envelope.candidateId(), masked, envelope.sentBy());
        Message message = messages.getReferenceById(queue(templateKey, content.subject(), content.body(), kept, null));
        String full = renderBody(content.body(), values(envelope));
        message.seal(secrets.seal(full, secretContext(message.getId())));
        return message.getId();
    }

    /** Lie le texte chiffré à son message : recopié sur un autre, il ne se déchiffre pas. */
    static String secretContext(UUID messageId) {
        return "message:" + messageId;
    }

    @Override
    public UUID send(String subject, String body, Envelope envelope) {
        checkVariables(subject, body);
        return queue(null, subject, body, envelope, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageView> history(Collection<UUID> applicationIds) {
        return thread(applicationIds, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MessageView> conversation(Collection<UUID> applicationIds) {
        return thread(applicationIds, false);
    }

    private List<MessageView> thread(Collection<UUID> applicationIds, boolean withStaff) {
        Stream<MessageView> sent = messages.findByApplicationIdIn(applicationIds).stream()
                .filter(m -> withStaff || !m.isToStaff())
                .map(Message::toView);
        Stream<MessageView> received = replies.findByApplicationIdIn(applicationIds).stream()
                .map(CandidateReply::toView);
        return Stream.concat(sent, received)
                .sorted(Comparator.comparing(MessageView::queuedAt).reversed())
                .toList();
    }

    @Override
    public void receive(UUID applicationId, UUID candidateId, String body) {
        replies.save(new CandidateReply(applicationId, candidateId, body));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> withUnreadReplies(Collection<UUID> applicationIds) {
        return applicationIds.isEmpty() ? Set.of() : Set.copyOf(replies.unread(applicationIds));
    }

    @Override
    public void markRepliesRead(Collection<UUID> applicationIds, UUID userId) {
        if (!applicationIds.isEmpty()) {
            replies.markRead(applicationIds, userId, clock.instant());
        }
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
        Map<String, String> sample = Map.ofEntries(Map.entry("candidate.firstName", "Salma"),
                Map.entry("candidate.lastName", "Bennani"), Map.entry("offer.title", "Développeur Java"),
                Map.entry("company.name", company.name()), Map.entry("stage.name", "Entretien"),
                Map.entry("trackingUrl", "https://carrieres.exemple.ma/suivi/…"),
                Map.entry("sender.name", "Recrutement"),
                Map.entry("interview.date", "mardi 29 décembre 2026 à 10:00"),
                Map.entry("interview.duration", "45 min"), Map.entry("interview.mode", "en visioconférence"),
                Map.entry("interview.place", "https://meet.jit.si/…"),
                Map.entry("interview.slots", "• mardi 29 décembre à 10:00\n• mercredi 30 décembre à 15:00"),
                Map.entry("interview.note", "Prévoyez une pièce d'identité."));
        return new Preview(TemplateRenderer.render(subject, sample), TemplateRenderer.render(body, sample), unknown);
    }

    /** Variables du message, avec l'entreprise et l'expéditeur. */
    private Map<String, String> values(Envelope envelope) {
        Map<String, String> values = new HashMap<>(envelope.variables());
        values.put("company.name", companies.get(TenantContext.require()).name());
        if (envelope.sentBy() != null) {
            UserView sender = users.byIds(List.of(envelope.sentBy())).get(envelope.sentBy());
            values.put("sender.name", sender == null ? "" : sender.fullName());
        } else {
            values.putIfAbsent("sender.name", values.get("company.name"));
        }
        return values;
    }

    private static String renderBody(String body, Map<String, String> values) {
        return TemplateRenderer.render(body, values).replaceAll("\n{3,}", "\n\n");
    }

    private UUID queue(String templateKey, String subject, String body, Envelope envelope, Invitation invitation) {
        Map<String, String> values = values(envelope);
        // L'objet tient sur une ligne : pas d'injection d'en-têtes par une variable.
        String renderedSubject = TemplateRenderer.render(subject, values).replaceAll("[\\r\\n]+", " ").strip();
        Message message = new Message(envelope.applicationId(), envelope.candidateId(), templateKey,
                envelope.email(), envelope.name(), envelope.locale(),
                renderedSubject.length() > 250 ? renderedSubject.substring(0, 250) : renderedSubject,
                renderBody(body, values), envelope.sentBy());
        if (invitation != null) {
            message.attach(invitation);
        }
        messages.save(message);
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
        replies.findByCandidateId(fromCandidateId).forEach(r -> r.moveTo(toCandidateId));
    }
}

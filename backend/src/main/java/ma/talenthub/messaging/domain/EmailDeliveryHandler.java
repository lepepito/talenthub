package ma.talenthub.messaging.domain;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.CompanyView;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.messaging.MessageStatus;
import ma.talenthub.shared.crypto.SecretBox;
import ma.talenthub.shared.jobs.JobHandler;
import ma.talenthub.shared.tenant.TenantContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;

/** Envoie un message mis en file. La connexion à la base n'est pas retenue pendant l'envoi SMTP. */
@Component
class EmailDeliveryHandler implements JobHandler {

    private record Outgoing(String to, String toName, String locale, String subject, String body, String companyName,
            String brandColor, String replyTo, String replyToName, String calendar, String calendarMethod) {
    }

    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"']+");

    private final MessageRepository messages;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final JavaMailSender mailSender;
    private final MailProperties properties;
    private final TransactionTemplate transaction;
    private final Clock clock;
    private final SecretBox secrets;

    EmailDeliveryHandler(MessageRepository messages, CompanyDirectory companies, UserDirectory users,
            JavaMailSender mailSender, MailProperties properties, PlatformTransactionManager transactionManager,
            Clock clock, SecretBox secrets) {
        this.messages = messages;
        this.companies = companies;
        this.users = users;
        this.mailSender = mailSender;
        this.properties = properties;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.secrets = secrets;
    }

    @Override
    public String type() {
        return MessagingService.SEND_JOB;
    }

    @Override
    public void handle(JsonNode payload) throws Exception {
        UUID id = UUID.fromString(payload.path("messageId").asString());
        Outgoing outgoing = transaction.execute(status -> messages.findById(id)
                .filter(m -> m.status() == MessageStatus.QUEUED)
                .map(this::prepare)
                .orElse(null));
        if (outgoing == null) {
            return; // Déjà envoyé (tâche rejouée) ou supprimé entre-temps.
        }
        send(outgoing);
        transaction.executeWithoutResult(status -> messages.findById(id).ifPresent(m -> m.markSent(clock.instant())));
    }

    @Override
    public void onFinalFailure(JsonNode payload, Exception error) {
        UUID id = UUID.fromString(payload.path("messageId").asString());
        transaction.executeWithoutResult(status -> messages.findById(id).ifPresent(m -> m.markFailed(error.toString())));
    }

    private Outgoing prepare(Message message) {
        CompanyView company = companies.get(TenantContext.require());
        UserView sender = message.sentBy() == null
                ? null
                : users.byIds(List.of(message.sentBy())).get(message.sentBy());
        String body = message.sealedBody() == null
                ? message.body()
                : secrets.open(message.sealedBody(), MessagingService.secretContext(message.getId()));
        return new Outgoing(message.toEmail(), message.toName(), message.locale(), message.subject(), body,
                company.name(), company.brandColor(), sender == null ? null : sender.email(),
                sender == null ? null : sender.fullName(), message.calendar(), message.calendarMethod());
    }

    private void send(Outgoing outgoing) throws MessagingException, UnsupportedEncodingException {
        var mime = mailSender.createMimeMessage();
        var helper = new MimeMessageHelper(mime, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
                StandardCharsets.UTF_8.name());
        helper.setFrom(new InternetAddress(properties.from(), outgoing.companyName(), StandardCharsets.UTF_8.name()));
        helper.setTo(new InternetAddress(outgoing.to(), outgoing.toName(), StandardCharsets.UTF_8.name()));
        if (outgoing.replyTo() != null) {
            helper.setReplyTo(new InternetAddress(outgoing.replyTo(), outgoing.replyToName(),
                    StandardCharsets.UTF_8.name()));
        }
        helper.setSubject(outgoing.subject());
        helper.setText(outgoing.body(), html(outgoing));
        if (outgoing.calendar() != null) {
            helper.addAttachment("entretien.ics",
                    new ByteArrayResource(outgoing.calendar().getBytes(StandardCharsets.UTF_8)),
                    "text/calendar; charset=UTF-8; method=" + outgoing.calendarMethod());
        }
        mailSender.send(mime);
    }

    /** Version HTML sobre du texte : contenu échappé, liens cliquables, sens d'écriture respecté. */
    static String html(Outgoing outgoing) {
        String escaped = HtmlUtils.htmlEscape(outgoing.body(), StandardCharsets.UTF_8.name());
        String linked = URL.matcher(escaped).replaceAll(match -> "<a href=\"" + match.group() + "\" style=\"color:"
                + outgoing.brandColor() + "\">" + match.group() + "</a>");
        String direction = "ar".equals(outgoing.locale()) ? "rtl" : "ltr";
        return "<!doctype html><html lang=\"" + outgoing.locale() + "\" dir=\"" + direction + "\"><body "
                + "style=\"margin:0;background:#f4f5f7;font-family:Arial,sans-serif;color:#171c33\">"
                + "<div style=\"max-width:560px;margin:0 auto;padding:24px\">"
                + "<div style=\"border-top:4px solid " + outgoing.brandColor() + ";background:#ffffff;padding:24px\">"
                + "<p style=\"margin:0 0 16px;font-weight:bold\">"
                + HtmlUtils.htmlEscape(outgoing.companyName(), StandardCharsets.UTF_8.name()) + "</p>"
                + "<div style=\"line-height:1.6;white-space:pre-wrap\">" + linked + "</div>"
                + "</div></div></body></html>";
    }
}

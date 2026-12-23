package ma.talenthub.messaging.domain;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.Map;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.SupportAccessOpened;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.security.Role;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Les administrateurs sont prévenus dès que l'éditeur ouvre un accès à leur espace. */
@Component
class SupportAccessNotifier {

    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final Messaging messaging;
    private final UrlProperties urls;

    SupportAccessNotifier(CompanyDirectory companies, UserDirectory users, Messaging messaging, UrlProperties urls) {
        this.companies = companies;
        this.users = users;
        this.messaging = messaging;
        this.urls = urls;
    }

    @EventListener
    void on(SupportAccessOpened event) {
        ZoneId zone = ZoneId.of(companies.get(event.companyId()).timezone());
        users.activeUsers().stream().filter(user -> user.role() == Role.COMPANY_ADMIN).forEach(admin -> {
            String language = admin.locale() != null && admin.locale().startsWith("ar") ? "ar"
                    : admin.locale() != null && admin.locale().startsWith("en") ? "en" : "fr";
            Locale format = switch (language) {
                case "ar" -> Locale.of("ar", "MA");
                case "en" -> Locale.UK;
                default -> Locale.FRANCE;
            };
            String until = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
                    .withLocale(format)
                    .format(event.until().atZone(zone));
            messaging.sendTemplate(Messaging.STAFF_SUPPORT_ACCESS, new Messaging.Envelope(admin.email(),
                    admin.fullName(), language, null, null, Map.of(
                            "support.until", until,
                            "support.reason", event.reason(),
                            "recruiterUrl", urls.recruiter() + "/journal"), null));
        });
    }
}

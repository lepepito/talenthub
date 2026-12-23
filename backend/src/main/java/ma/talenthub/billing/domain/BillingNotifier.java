package ma.talenthub.billing.domain;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.messaging.Messaging;
import ma.talenthub.shared.UrlProperties;
import ma.talenthub.shared.quota.Metric;
import ma.talenthub.shared.security.Role;
import org.springframework.stereotype.Component;

/** E-mails de facturation aux administrateurs de l'entreprise, chacun dans sa langue. */
@Component
class BillingNotifier {

    private final UserDirectory users;
    private final Messaging messaging;
    private final UrlProperties urls;

    BillingNotifier(UserDirectory users, Messaging messaging, UrlProperties urls) {
        this.users = users;
        this.messaging = messaging;
        this.urls = urls;
    }

    void quota(Plan plan, Metric metric, long used, int limit, int level) {
        toAdmins(Messaging.STAFF_QUOTA_ALERT, language -> Map.of(
                "plan.name", plan.getName(),
                "quota.label", label(metric, language),
                "quota.used", String.valueOf(used),
                "quota.limit", String.valueOf(limit),
                "quota.percent", String.valueOf(used * 100 / limit),
                "quota.consequence", consequence(metric, level, language)));
    }

    void trialEnding(LocalDate end) {
        toAdmins(Messaging.STAFF_TRIAL_ENDING, language -> Map.of("trial.end", date(end, language)));
    }

    void invoiceIssued(Invoice invoice) {
        toAdmins(Messaging.STAFF_INVOICE_ISSUED, language -> Map.of(
                "plan.name", invoice.getPlanName(),
                "invoice.number", invoice.getNumber(),
                "invoice.amount", amount(invoice.getAmountInclTax(), language),
                "invoice.due", date(invoice.getDueOn(), language)));
    }

    private void toAdmins(String template, Function<String, Map<String, String>> variables) {
        users.activeUsers().stream().filter(user -> user.role() == Role.COMPANY_ADMIN).forEach(admin -> {
            String language = language(admin.locale());
            Map<String, String> values = new HashMap<>(variables.apply(language));
            values.put("recruiterUrl", urls.recruiter() + "/abonnement");
            messaging.sendTemplate(template, new Messaging.Envelope(admin.email(), admin.fullName(), language, null,
                    null, values, null));
        });
    }

    private static String language(String locale) {
        return locale != null && (locale.startsWith("ar") || locale.startsWith("en")) ? locale.substring(0, 2) : "fr";
    }

    private static Locale format(String language) {
        return switch (language) {
            case "ar" -> Locale.of("ar", "MA");
            case "en" -> Locale.UK;
            default -> Locale.FRANCE;
        };
    }

    private static String date(LocalDate date, String language) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(format(language)).format(date);
    }

    static String date(Instant instant, ZoneId zone, String language) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, FormatStyle.SHORT)
                .withLocale(format(language))
                .format(instant.atZone(zone));
    }

    private static String amount(BigDecimal value, String language) {
        NumberFormat number = NumberFormat.getNumberInstance(format(language));
        number.setMinimumFractionDigits(2);
        number.setMaximumFractionDigits(2);
        return number.format(value) + ("ar".equals(language) ? " درهم" : " MAD");
    }

    private static String label(Metric metric, String language) {
        return switch (language) {
            case "ar" -> switch (metric) {
                case OFFERS -> "العروض المنشورة";
                case USERS -> "الحسابات النشطة";
                case APPLICATIONS -> "طلبات هذا الشهر";
            };
            case "en" -> switch (metric) {
                case OFFERS -> "published offers";
                case USERS -> "active accounts";
                case APPLICATIONS -> "applications this month";
            };
            default -> switch (metric) {
                case OFFERS -> "offres publiées";
                case USERS -> "comptes actifs";
                case APPLICATIONS -> "candidatures ce mois-ci";
            };
        };
    }

    private static String consequence(Metric metric, int level, String language) {
        if (level < 100) {
            return switch (language) {
                case "ar" -> "ننبهكم قبل بلوغ الحد.";
                case "en" -> "We are letting you know before you reach the limit.";
                default -> "Nous vous prévenons avant que la limite soit atteinte.";
            };
        }
        return switch (language) {
            case "ar" -> switch (metric) {
                case OFFERS -> "لنشر عرض جديد، أغلقوا عرضا آخر أو غيّروا الباقة.";
                case USERS -> "لإضافة حساب، عطّلوا حسابا آخر أو غيّروا الباقة.";
                case APPLICATIONS -> "تستمر الطلبات في الوصول، لكن نشر عروض جديدة متوقف إلى الشهر المقبل ما لم "
                        + "تغيّروا الباقة.";
            };
            case "en" -> switch (metric) {
                case OFFERS -> "To publish another offer, close one or upgrade your plan.";
                case USERS -> "To add an account, deactivate one or upgrade your plan.";
                case APPLICATIONS -> "Applications keep coming in, but publishing new offers is paused until next "
                        + "month unless you upgrade.";
            };
            default -> switch (metric) {
                case OFFERS -> "Pour publier une nouvelle offre, clôturez-en une ou changez de forfait.";
                case USERS -> "Pour ajouter un compte, désactivez-en un ou changez de forfait.";
                case APPLICATIONS -> "Les candidatures continuent d'arriver, mais la publication de nouvelles offres "
                        + "est suspendue jusqu'au mois prochain, sauf changement de forfait.";
            };
        };
    }
}

package ma.talenthub.interviews.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import ma.talenthub.interviews.InterviewMode;

/** Dates et formules des messages d'entretien, dans la langue du destinataire. */
final class Wording {

    private Wording() {
    }

    static String language(String locale) {
        return switch (locale == null ? "" : locale) {
            case "ar" -> "ar";
            case "en" -> "en";
            default -> "fr";
        };
    }

    /** « mardi 29 décembre 2026 à 10:00 (Casablanca, UTC+1) ». */
    static String date(Instant instant, ZoneId zone, String locale) {
        ZonedDateTime time = instant.atZone(zone);
        return switch (language(locale)) {
            case "ar" -> format(time, "EEEE d MMMM yyyy، 'على الساعة' HH:mm", Locale.of("ar", "MA"));
            case "en" -> format(time, "EEEE d MMMM yyyy 'at' HH:mm", Locale.UK);
            default -> format(time, "EEEE d MMMM yyyy 'à' HH:mm", Locale.FRANCE);
        } + " (" + zoneLabel(time) + ")";
    }

    static String duration(int minutes, String locale) {
        return switch (language(locale)) {
            case "ar" -> minutes + " دقيقة";
            default -> minutes + " min";
        };
    }

    /** « entretien {en visioconférence} » : la formule suit le mot « entretien ». */
    static String mode(InterviewMode mode, String locale) {
        return switch (language(locale)) {
            case "ar" -> switch (mode) {
                case VIDEO -> "عن بعد عبر الفيديو";
                case ONSITE -> "حضورية";
                case PHONE -> "هاتفية";
            };
            case "en" -> switch (mode) {
                case VIDEO -> "a video call";
                case ONSITE -> "on site";
                case PHONE -> "by phone";
            };
            default -> switch (mode) {
                case VIDEO -> "en visioconférence";
                case ONSITE -> "sur place";
                case PHONE -> "par téléphone";
            };
        };
    }

    static String phoneNotice(String phone, String locale) {
        String number = phone == null ? "" : " " + phone;
        return switch (language(locale)) {
            case "ar" -> "سنتصل بك على رقمك" + number;
            case "en" -> "We will call you" + (phone == null ? "" : " on" + number);
            default -> "Nous vous appellerons" + (phone == null ? "" : " au" + number);
        };
    }

    static String subjectFor(String candidate, String company, String locale) {
        return switch (language(locale)) {
            case "ar" -> "مقابلة: " + candidate + " / " + company;
            case "en" -> "Interview: " + candidate + " / " + company;
            default -> "Entretien : " + candidate + " / " + company;
        };
    }

    static String erasedSubject(String locale) {
        return switch (language(locale)) {
            case "ar" -> "مقابلة ملغاة";
            case "en" -> "Cancelled interview";
            default -> "Entretien annulé";
        };
    }

    private static String format(ZonedDateTime time, String pattern, Locale locale) {
        return DateTimeFormatter.ofPattern(pattern, locale).format(time);
    }

    private static String zoneLabel(ZonedDateTime time) {
        String id = time.getZone().getId();
        String city = id.substring(id.lastIndexOf('/') + 1).replace('_', ' ');
        ZoneOffset offset = time.getOffset();
        int minutes = offset.getTotalSeconds() / 60;
        String utc = "UTC" + (minutes == 0 ? ""
                : (minutes > 0 ? "+" : "-") + Math.abs(minutes) / 60
                        + (minutes % 60 == 0 ? "" : ":" + String.format("%02d", Math.abs(minutes) % 60)));
        if (id.equals("UTC") || id.equals("Z")) {
            return utc;
        }
        // « Casablanca, UTC » seul laisse croire à une erreur : on écrit le décalage, même nul.
        return city + ", " + (minutes == 0 ? "UTC+0" : utc);
    }
}

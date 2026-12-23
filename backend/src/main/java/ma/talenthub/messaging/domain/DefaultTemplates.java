package ma.talenthub.messaging.domain;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import ma.talenthub.messaging.Messaging;
import org.springframework.core.io.ClassPathResource;

/** Modèles fournis (ressources « messaging/{langue}/{clé}.txt » : objet, ligne vide, corps). */
final class DefaultTemplates {

    record Template(String name, String subject, String body) {
    }

    /** Modèles que chaque entreprise peut réécrire. */
    static final List<String> KEYS = List.of(Messaging.APPLICATION_RECEIVED, Messaging.APPLICATION_DUPLICATE,
            Messaging.STAGE_ADVANCED, Messaging.APPLICATION_REJECTED, Messaging.APPLICATION_WITHDRAWN,
            Messaging.INTERVIEW_PROPOSED, Messaging.INTERVIEW_CONFIRMED, Messaging.INTERVIEW_REMINDER,
            Messaging.INTERVIEW_CANCELLED, Messaging.OFFER_LETTER, Messaging.ASSESSMENT_INVITATION);

    /** Messages utilisés tels quels : droits sur les données et notifications à l'équipe. */
    private static final List<String> FIXED_KEYS = List.of(Messaging.DATA_EXPORT, Messaging.DATA_ERASURE,
            Messaging.STAFF_INTERVIEW_CONFIRMED,
            Messaging.STAFF_INTERVIEW_CANCELLED, Messaging.STAFF_INTERVIEW_ATTENTION,
            Messaging.STAFF_INTERVIEW_ERASED, Messaging.STAFF_CALENDAR_CLEANUP,
            Messaging.STAFF_EVALUATION_REQUESTED, Messaging.STAFF_CANDIDATE_MESSAGE, Messaging.PORTAL_LOGIN,
            Messaging.STAFF_QUOTA_ALERT, Messaging.STAFF_TRIAL_ENDING, Messaging.STAFF_INVOICE_ISSUED,
            Messaging.STAFF_SUPPORT_ACCESS, Messaging.STAFF_MENTION, Messaging.STAFF_REMINDER,
            Messaging.STAFF_APPROVAL_REQUESTED, Messaging.STAFF_APPROVAL_GRANTED, Messaging.STAFF_APPROVAL_REFUSED,
            Messaging.TALENT_POOL_REQUEST, Messaging.STAFF_DECISION_REQUESTED, Messaging.OFFER_LETTER_CODE,
            Messaging.OFFER_LETTER_SIGNED, Messaging.STAFF_LETTER_SIGNED, Messaging.STAFF_LETTER_DECLINED,
            Messaging.STAFF_ASSESSMENT_SUBMITTED, Messaging.AGENCY_SHARE_REQUEST, Messaging.STAFF_SHARE_ANSWERED,
            Messaging.STAFF_PARTNERSHIP_INVITED, Messaging.STAFF_PROFILE_RECEIVED);

    static final List<String> LOCALES = List.of("fr", "ar", "en");

    private static final Map<String, Map<String, String>> NAMES = Map.ofEntries(
            Map.entry(Messaging.APPLICATION_RECEIVED, Map.of("fr", "Candidature reçue", "ar", "تم استلام الطلب",
                    "en", "Application received")),
            Map.entry(Messaging.APPLICATION_DUPLICATE, Map.of("fr", "Candidature déjà envoyée", "ar",
                    "طلب مسجل مسبقا", "en", "Already applied")),
            Map.entry(Messaging.STAGE_ADVANCED, Map.of("fr", "Avancement de la candidature", "ar", "تقدم الطلب",
                    "en", "Application progress")),
            Map.entry(Messaging.APPLICATION_REJECTED, Map.of("fr", "Réponse négative", "ar", "رد سلبي", "en",
                    "Rejection")),
            Map.entry(Messaging.APPLICATION_WITHDRAWN, Map.of("fr", "Retrait confirmé", "ar", "تأكيد سحب الطلب",
                    "en", "Withdrawal confirmed")),
            Map.entry(Messaging.INTERVIEW_PROPOSED, Map.of("fr", "Créneaux d'entretien proposés", "ar",
                    "مواعيد مقترحة للمقابلة", "en", "Interview slots proposed")),
            Map.entry(Messaging.INTERVIEW_CONFIRMED, Map.of("fr", "Entretien confirmé", "ar", "تأكيد المقابلة",
                    "en", "Interview confirmed")),
            Map.entry(Messaging.INTERVIEW_REMINDER, Map.of("fr", "Rappel d'entretien", "ar", "تذكير بالمقابلة",
                    "en", "Interview reminder")),
            Map.entry(Messaging.INTERVIEW_CANCELLED, Map.of("fr", "Entretien annulé", "ar", "إلغاء المقابلة",
                    "en", "Interview cancelled")),
            Map.entry(Messaging.OFFER_LETTER, Map.of("fr", "Lettre d'offre à signer", "ar", "رسالة العرض للتوقيع",
                    "en", "Offer letter to sign")),
            Map.entry(Messaging.ASSESSMENT_INVITATION, Map.of("fr", "Invitation à un test", "ar",
                    "دعوة لاجتياز اختبار", "en", "Test invitation")));

    private static final Map<String, Template> CACHE = new ConcurrentHashMap<>();

    private DefaultTemplates() {
    }

    static Optional<Template> find(String key, String locale) {
        if (!KEYS.contains(key) && !FIXED_KEYS.contains(key)) {
            return Optional.empty();
        }
        String language = LOCALES.contains(locale) ? locale : "fr";
        return Optional.of(CACHE.computeIfAbsent(language + "/" + key, path -> load(path, key, language)));
    }

    private static Template load(String path, String key, String language) {
        try (var in = new ClassPathResource("messaging/" + path + ".txt").getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            int separator = text.indexOf("\n\n");
            return new Template(NAMES.getOrDefault(key, Map.of()).getOrDefault(language, key),
                    text.substring(0, separator).strip(),
                    text.substring(separator + 2).strip());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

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

    static final List<String> KEYS = List.of(Messaging.APPLICATION_RECEIVED, Messaging.APPLICATION_DUPLICATE,
            Messaging.STAGE_ADVANCED, Messaging.APPLICATION_REJECTED, Messaging.APPLICATION_WITHDRAWN);

    static final List<String> LOCALES = List.of("fr", "ar", "en");

    private static final Map<String, Map<String, String>> NAMES = Map.of(
            Messaging.APPLICATION_RECEIVED, Map.of("fr", "Candidature reçue", "ar", "تم استلام الطلب",
                    "en", "Application received"),
            Messaging.APPLICATION_DUPLICATE, Map.of("fr", "Candidature déjà envoyée", "ar", "طلب مسجل مسبقا",
                    "en", "Already applied"),
            Messaging.STAGE_ADVANCED, Map.of("fr", "Avancement de la candidature", "ar", "تقدم الطلب",
                    "en", "Application progress"),
            Messaging.APPLICATION_REJECTED, Map.of("fr", "Réponse négative", "ar", "رد سلبي", "en", "Rejection"),
            Messaging.APPLICATION_WITHDRAWN, Map.of("fr", "Retrait confirmé", "ar", "تأكيد سحب الطلب",
                    "en", "Withdrawal confirmed"));

    private static final Map<String, Template> CACHE = new ConcurrentHashMap<>();

    private DefaultTemplates() {
    }

    static Optional<Template> find(String key, String locale) {
        if (!KEYS.contains(key)) {
            return Optional.empty();
        }
        String language = LOCALES.contains(locale) ? locale : "fr";
        return Optional.of(CACHE.computeIfAbsent(language + "/" + key, path -> load(path, key, language)));
    }

    private static Template load(String path, String key, String language) {
        try (var in = new ClassPathResource("messaging/" + path + ".txt").getInputStream()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
            int separator = text.indexOf("\n\n");
            return new Template(NAMES.get(key).get(language), text.substring(0, separator).strip(),
                    text.substring(separator + 2).strip());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

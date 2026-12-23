package ma.talenthub.collaboration.domain;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Le texte d'une note cite un collègue par « @{identifiant} », pour survivre à un changement de nom. */
final class MentionText {

    private static final Pattern MENTION =
            Pattern.compile("@\\{([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})}");

    private MentionText() {
    }

    static Set<UUID> mentions(String body) {
        Set<UUID> ids = new LinkedHashSet<>();
        Matcher matcher = MENTION.matcher(body);
        while (matcher.find()) {
            ids.add(UUID.fromString(matcher.group(1)));
        }
        return ids;
    }

    /** Le texte lisible : chaque mention remplacée par « @ » et ce que {@code name} renvoie. */
    static String readable(String body, Function<UUID, String> name) {
        return MENTION.matcher(body)
                .replaceAll(match -> Matcher.quoteReplacement("@" + name.apply(UUID.fromString(match.group(1)))));
    }
}

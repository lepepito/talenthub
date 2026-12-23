package ma.talenthub.evaluations.domain;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

/** Grille proposée tant que l'équipe n'en a pas réglé une, dans la langue de l'entreprise. */
final class DefaultScorecard {

    private static final Map<String, List<String>> LABELS = Map.of(
            "fr", List.of("Compétences techniques", "Résolution de problèmes", "Communication",
                    "Motivation et adéquation au poste"),
            "ar", List.of("المهارات التقنية", "حل المشكلات", "التواصل", "الدافعية والملاءمة للمنصب"),
            "en", List.of("Technical skills", "Problem solving", "Communication", "Motivation and fit"));

    private static final List<Integer> WEIGHTS = List.of(5, 3, 3, 2);

    private DefaultScorecard() {
    }

    /** Les identifiants dépendent de l'étape seule : un brouillon les retrouve d'une lecture à l'autre. */
    static List<Criterion> forStage(UUID stageId, String locale) {
        List<String> labels = LABELS.getOrDefault(locale, LABELS.get("fr"));
        return IntStream.range(0, labels.size())
                .mapToObj(i -> new Criterion(
                        UUID.nameUUIDFromBytes((stageId + ":" + i).getBytes(StandardCharsets.UTF_8)),
                        labels.get(i), WEIGHTS.get(i)))
                .toList();
    }
}

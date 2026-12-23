package ma.talenthub.parsing;

import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Distingue une compétence pratiquée d'une compétence seulement découverte, d'après les mots qui
 * l'entourent : « Notions : Java », « bases en SQL », « Python (débutant) », « basic knowledge of
 * Kafka ».
 */
final class SkillLevel {

    private static final String QUALIFIER = Stream.of("notions", "notions? (?:de|d'|en)", "connaissances? de base",
                    "bases? (?:de|d'|en|du)(?! ?donnees)", "initiation (?:a|au|aux)", "(?:niveau )?debutant(?:e)?",
                    "niveau (?:de base|elementaire)", "basic (?:knowledge|understanding|skills?)", "basics", "beginner",
                    "familiar(?:ity)? with", "معرفة أولية", "مبادئ", "أساسيات", "مبتدئ", "إلمام ب")
            .map(TextFolding::fold)
            .collect(Collectors.joining("|", "(?:", ")"));

    /** La ligne entière est annoncée comme des notions : « Notions : Java, C ». */
    private static final Pattern LINE_LABEL = Pattern.compile(
            "^\\s*(?:[•\\-–*·▪●]\\s*)?" + QUALIFIER + "[^:：\\n]{0,30}[:：]");

    /** Le qualificatif précède la compétence dans la même énumération : « notions de Python ». */
    private static final Pattern BEFORE = Pattern.compile("(?<![\\p{L}])" + QUALIFIER + "(?![\\p{L}])");

    /** Ou la suit immédiatement : « Python (notions) », « Docker : débutant ». */
    private static final Pattern AFTER = Pattern.compile(
            "^\\s*[(\\[:\\-–—]?\\s*(?:notions|(?:niveau )?debutant(?:e)?|niveau de base|bases|basics|beginner|مبتدئ)(?![\\p{L}])");

    private static final String SEPARATORS = ",;•|·،؛";

    private SkillLevel() {
    }

    /** @param folded texte plié du CV ; la compétence occupe {@code [start, end[} */
    static boolean basic(String folded, int start, int end) {
        int lineStart = folded.lastIndexOf('\n', start) + 1;
        int lineEnd = folded.indexOf('\n', end);
        String line = folded.substring(lineStart, lineEnd < 0 ? folded.length() : lineEnd);
        if (LINE_LABEL.matcher(line).find()) {
            return true;
        }
        int from = start - lineStart;
        while (from > 0 && SEPARATORS.indexOf(line.charAt(from - 1)) < 0) {
            from--;
        }
        return BEFORE.matcher(line.substring(from, start - lineStart)).find()
                || AFTER.matcher(line.substring(end - lineStart)).find();
    }
}

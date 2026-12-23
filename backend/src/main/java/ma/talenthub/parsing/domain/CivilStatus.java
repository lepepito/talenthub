package ma.talenthub.parsing.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import ma.talenthub.parsing.TextFolding;

/**
 * Mentions d'état civil d'un CV. Un lieu de naissance n'est pas la ville où habite le candidat : le
 * prendre pour elle ferait dépendre le score de son origine (C6).
 */
final class CivilStatus {

    private static final Pattern BIRTH = Pattern.compile("(?<![\\p{L}])(?:nee?(?:\\(e\\))? (?:le|a|en)"
            + "|naissance|born|birth|originaire|"
            + TextFolding.fold("مزداد|مزدادة|مواليد|الازدياد|الميلاد") + ")(?![\\p{L}])");

    /** Ce qui sépare vraiment deux informations sur une même ligne ; une virgule n'en sépare pas. */
    private static final Pattern SEPARATOR = Pattern.compile("[|•·\\t]| {3,}");

    private CivilStatus() {
    }

    /** La ligne pliée, sans ce qui suit une mention de naissance jusqu'au prochain séparateur. */
    static String withoutBirthPlace(String folded) {
        return SEPARATOR.splitAsStream(folded)
                .map(part -> {
                    Matcher birth = BIRTH.matcher(part);
                    return birth.find() ? part.substring(0, birth.start()) : part;
                })
                .collect(Collectors.joining(" "));
    }
}

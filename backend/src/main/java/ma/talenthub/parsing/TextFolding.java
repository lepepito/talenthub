package ma.talenthub.parsing;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Texte comparable : minuscules et sans accents. Chaque caractère est traité seul, le résultat a
 * donc la même longueur que l'original et les positions trouvées restent valables dans celui-ci.
 */
public final class TextFolding {

    private TextFolding() {
    }

    public static String fold(String text) {
        if (text == null) {
            return "";
        }
        char[] out = new char[text.length()];
        for (int i = 0; i < text.length(); i++) {
            out[i] = fold(text.charAt(i));
        }
        return new String(out);
    }

    private static char fold(char c) {
        if (c < 128) {
            return Character.toLowerCase(c);
        }
        // Espaces insécables et apostrophes typographiques, fréquentes dans les CV.
        if (c == '\u00a0' || c == '\u202f' || c == '\u2007') {
            return ' ';
        }
        if (c == '’' || c == '‘' || c == 'ʼ') {
            return '\'';
        }
        String decomposed = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD);
        return Character.toLowerCase(decomposed.charAt(0));
    }

    /** Clé de comparaison de deux noms : pliée, espaces réduits. */
    public static String key(String text) {
        return fold(text).replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }
}

package ma.talenthub.candidates.domain;

/** Numéros de téléphone comparables, au format international (indicatif du Maroc par défaut). */
final class Phones {

    private Phones() {
    }

    /** {@code null} si la valeur ne ressemble pas à un numéro : elle ne servira pas à comparer. */
    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        // « +212 (0) 6… » : le zéro entre parenthèses ne fait pas partie du numéro international.
        String digits = raw.replace("(0)", "").replaceAll("[^0-9+]", "");
        if (digits.startsWith("00")) {
            digits = "+" + digits.substring(2);
        } else if (digits.startsWith("0") && digits.length() == 10) {
            digits = "+212" + digits.substring(1);
        } else if (digits.length() == 9 && digits.matches("[5-7][0-9]{8}")) {
            digits = "+212" + digits;
        } else if (!digits.startsWith("+")) {
            digits = "+" + digits;
        }
        if (digits.startsWith("+2120")) {
            digits = "+212" + digits.substring(5);
        }
        return digits.matches("\\+[1-9][0-9]{7,14}") ? digits : null;
    }
}

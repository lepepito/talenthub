package ma.talenthub.parsing.domain;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import ma.talenthub.parsing.TextFolding;

/** Périodes écrites dans un CV : « janv. 2021 – présent », « 06/2019 - 08/2019 », « depuis 2022 ». */
final class DateRanges {

    /**
     * @param end      dernier mois inclus, {@code null} si la période est en cours
     * @param from     début de la période dans la ligne
     * @param to       fin de la période dans la ligne
     * @param ordinal  premier mois, compté depuis l'an 0
     * @param limit    mois suivant le dernier, compté depuis l'an 0
     * @param yearOnly la fin est donnée par une année seule, sans mois
     */
    record Range(YearMonth start, YearMonth end, int from, int to, int ordinal, int limit, boolean yearOnly) {

        int months() {
            return Math.max(1, limit - ordinal);
        }
    }

    private enum Type {
        DATE, MONTH, OPEN, SINCE, SEPARATOR
    }

    private record Token(Type type, Integer month, int year, int start, int end) {
    }

    private static final Map<String, Integer> MONTHS = new HashMap<>();

    static {
        String[][] names = {
                {"janvier", "janv", "jan", "january", "يناير"},
                {"fevrier", "fevr", "fev", "feb", "february", "فبراير"},
                {"mars", "mar", "march", "مارس"},
                {"avril", "avr", "apr", "april", "أبريل", "إبريل"},
                {"mai", "may", "ماي", "مايو"},
                {"juin", "june", "jun", "يونيو"},
                {"juillet", "juil", "july", "jul", "يوليو", "يوليوز"},
                {"aout", "aug", "august", "أغسطس", "غشت"},
                {"septembre", "sept", "sep", "september", "سبتمبر", "شتنبر"},
                {"octobre", "oct", "october", "أكتوبر"},
                {"novembre", "nov", "november", "نوفمبر", "نونبر"},
                {"decembre", "dec", "december", "ديسمبر", "دجنبر"}};
        for (int month = 0; month < names.length; month++) {
            for (String name : names[month]) {
                MONTHS.put(TextFolding.fold(name), month + 1);
            }
        }
    }

    private static final String MONTH_NAMES = MONTHS.keySet().stream()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .map(Pattern::quote)
            .collect(Collectors.joining("|"));

    private static final String YEAR = "(?:19|20)\\d{2}";

    /** Les mots doivent être entiers ; les tirets, eux, peuvent toucher les années (« 2019-2021 »). */
    private static final Pattern TOKEN = Pattern.compile("(?<![\\p{L}\\p{N}])(?:"
            + "(?<named>(?<month>" + MONTH_NAMES + ")\\.?\\s*(?<year>" + YEAR + "))(?!\\p{N})"
            + "|(?<numbered>(?:(?:0?[1-9]|[12]\\d|3[01])[/.])?(?<mnum>0?[1-9]|1[0-2])\\s?[/.-]\\s?(?<year2>" + YEAR + "))(?!\\p{N})"
            + "|(?<plain>" + YEAR + ")(?!\\p{N})"
            + "|(?<monthonly>" + MONTH_NAMES + ")\\.?(?![\\p{L}])"
            + "|(?<open>present|aujourd'hui|actuellement|actuel|ce jour|en cours|now|current|today|الان|حاليا)(?![\\p{L}])"
            + "|(?<since>depuis|since|a partir de|منذ)(?![\\p{L}])"
            + ")|(?<sep>-|–|—|~|→|(?<!\\p{L})(?:jusqu'au|jusqu'a|au|to|a|حتى|الى)(?!\\p{L}))");

    private DateRanges() {
    }

    static List<Range> find(String folded, YearMonth now) {
        List<Token> tokens = tokens(folded);
        List<Range> ranges = new ArrayList<>();
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            boolean since = token.type() == Type.SINCE;
            if (since) {
                if (++i >= tokens.size()) {
                    break;
                }
                token = tokens.get(i);
            }
            if (token.type() != Type.DATE && token.type() != Type.MONTH) {
                continue;
            }
            Token separator = i + 1 < tokens.size() ? tokens.get(i + 1) : null;
            Token end = i + 2 < tokens.size() ? tokens.get(i + 2) : null;
            boolean complete = separator != null && end != null && separator.type() == Type.SEPARATOR
                    && (end.type() == Type.DATE || end.type() == Type.OPEN)
                    && adjacent(folded, token, separator) && adjacent(folded, separator, end);
            if (complete) {
                // « juillet – août 2024 » : le premier mois prend l'année du second.
                if (token.type() == Type.MONTH) {
                    if (end.type() == Type.OPEN) {
                        continue;
                    }
                    token = new Token(Type.DATE, token.month(), end.year(), token.start(), token.end());
                }
                add(ranges, range(token, end.type() == Type.OPEN ? null : end, token.start(), end.end(), now), now);
                i += 2;
            } else if (since && token.type() == Type.DATE) {
                add(ranges, range(token, null, tokens.get(i - 1).start(), token.end(), now), now);
            }
        }
        return ranges;
    }

    private static List<Token> tokens(String folded) {
        List<Token> tokens = new ArrayList<>();
        Matcher m = TOKEN.matcher(folded);
        while (m.find()) {
            Token token;
            if (m.group("named") != null) {
                token = new Token(Type.DATE, MONTHS.get(m.group("month")), Integer.parseInt(m.group("year")),
                        m.start(), m.end());
            } else if (m.group("numbered") != null) {
                token = new Token(Type.DATE, Integer.parseInt(m.group("mnum")), Integer.parseInt(m.group("year2")),
                        m.start(), m.end());
            } else if (m.group("plain") != null) {
                token = new Token(Type.DATE, null, Integer.parseInt(m.group("plain")), m.start(), m.end());
            } else if (m.group("monthonly") != null) {
                token = new Token(Type.MONTH, MONTHS.get(m.group("monthonly")), 0, m.start(), m.end());
            } else {
                Type type = m.group("open") != null ? Type.OPEN : m.group("since") != null ? Type.SINCE : Type.SEPARATOR;
                token = new Token(type, null, 0, m.start(), m.end());
            }
            tokens.add(token);
        }
        return tokens;
    }

    /** Rien d'autre que des espaces et de la ponctuation entre les deux. */
    private static boolean adjacent(String folded, Token left, Token right) {
        String gap = folded.substring(left.end(), right.start());
        return gap.length() <= 4 && gap.chars().noneMatch(Character::isLetterOrDigit);
    }

    private static Range range(Token start, Token end, int from, int to, YearMonth now) {
        YearMonth first = YearMonth.of(start.year(), start.month() == null ? 1 : start.month());
        int ordinal = first.getYear() * 12 + first.getMonthValue() - 1;
        if (end == null) {
            return new Range(first, null, from, to, ordinal, now.getYear() * 12 + now.getMonthValue(), false);
        }
        YearMonth last;
        int limit;
        if (end.month() != null) {
            last = YearMonth.of(end.year(), end.month());
            limit = end.year() * 12 + end.month();
        } else if (end.year() > start.year()) {
            // « 2019 – 2021 » : deux ans, pas trois.
            last = YearMonth.of(end.year(), 1);
            limit = end.year() * 12;
        } else {
            last = YearMonth.of(end.year(), 12);
            limit = end.year() * 12 + 12;
        }
        return new Range(first, last, from, to, ordinal, limit, end.month() == null);
    }

    /** Les périodes à l'envers, futures ou d'avant 1970 sont des erreurs de lecture. */
    private static void add(List<Range> ranges, Range range, YearMonth now) {
        if (range.start().getYear() >= 1970 && !range.start().isAfter(now.plusMonths(6))
                && (range.end() == null || !range.end().isBefore(range.start()))) {
            ranges.add(range);
        }
    }

    /** Durée totale couverte, les périodes qui se chevauchent n'étant comptées qu'une fois. */
    static int totalMonths(List<Range> ranges) {
        List<Range> sorted = ranges.stream().sorted(Comparator.comparingInt(Range::ordinal)).toList();
        int total = 0;
        int covered = Integer.MIN_VALUE;
        for (Range range : sorted) {
            int start = Math.max(range.ordinal(), covered);
            if (range.limit() > start) {
                total += range.limit() - start;
                covered = range.limit();
            }
        }
        return total;
    }
}

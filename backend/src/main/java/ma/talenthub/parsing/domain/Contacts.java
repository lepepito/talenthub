package ma.talenthub.parsing.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import ma.talenthub.parsing.Referential;
import ma.talenthub.parsing.TextFolding;

/** Identité et coordonnées, lues dans le haut du CV. */
final class Contacts {

    /** @param line position de la ligne du nom */
    record Name(String first, String last, int line) {
    }

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\p{N}+])(?:(?:(?:\\+|00)\\s?212[\\s.-]?(?:\\(0\\)[\\s.-]?)?|0)[5-7](?:[\\s.-]?\\d{2}){4}"
                    + "|\\+(?!212)\\d{1,3}(?:[\\s.-]?\\d{1,4}){2,5})(?![\\p{N}])");

    /** Villes reconnues, avec leurs écritures courantes. */
    private static final Map<String, String> CITIES = new LinkedHashMap<>();

    static {
        String[] cities = {"Casablanca|casa|الدار البيضاء", "Rabat|الرباط", "Salé|سلا", "Témara|تمارة",
                "Kénitra|القنيطرة", "Tanger|tangier|طنجة", "Tétouan|تطوان", "Fès|fez|فاس", "Meknès|مكناس",
                "Marrakech|marrakesh|مراكش", "Safi|آسفي", "Essaouira|الصويرة", "El Jadida|الجديدة", "Settat|سطات",
                "Mohammédia|المحمدية", "Béni Mellal|بني ملال", "Khouribga|خريبكة", "Oujda|وجدة", "Nador|الناظور",
                "Agadir|أكادير", "Laâyoune|العيون", "Dakhla|الداخلة", "Errachidia|الرشيدية", "Ouarzazate|ورزازات",
                "Berkane|بركان", "Taza|تازة", "Larache|العرائش", "Khémisset|الخميسات", "Al Hoceïma|الحسيمة",
                "Guelmim|كلميم", "Ben Guerir|ابن جرير", "Youssoufia|اليوسفية", "Berrechid|برشيد", "Skhirat|الصخيرات",
                "Paris", "Lyon", "Lille", "Toulouse", "Nantes", "Montpellier", "Bordeaux", "Marseille", "Grenoble",
                "Madrid", "Barcelona", "Montréal", "Bruxelles", "Genève", "Tunis", "Dakar"};
        for (String entry : cities) {
            String[] names = entry.split("\\|");
            Arrays.stream(names).forEach(n -> CITIES.put(TextFolding.fold(n), names[0]));
        }
    }

    private static final Pattern CITY = Pattern.compile("(?<![\\p{L}])(?:" + CITIES.keySet().stream()
            .sorted((a, b) -> b.length() - a.length())
            .map(Pattern::quote)
            .collect(Collectors.joining("|")) + ")(?![\\p{L}])");

    private static final Pattern NAME_WORD = Pattern.compile("\\p{L}[\\p{L}'’.-]*");

    private static final Pattern NOT_A_NAME = Pattern.compile(
            "(?<![\\p{L}])(?:cv|curriculum|vitae|resume|etudiant|etudiante|student|ingenieur|engineer|stage|stagiaire"
                    + "|profil|experience|formation|competences|contact|email|e-mail|telephone|adresse|address"
                    + "|universite|ecole|university|school|المهندس|طالب|السيرة|الذاتية)(?![\\p{L}])");

    private Contacts() {
    }

    static Optional<String> email(String text) {
        Matcher m = EMAIL.matcher(text);
        return m.find() ? Optional.of(m.group().toLowerCase(Locale.ROOT)) : Optional.empty();
    }

    static Optional<String> phone(String text) {
        Matcher m = PHONE.matcher(text);
        while (m.find()) {
            String digits = m.group().replaceAll("\\D", "");
            if (digits.length() >= 9 && digits.length() <= 15) {
                return Optional.of(m.group().strip());
            }
        }
        return Optional.empty();
    }

    /** Première ville citée dans l'en-tête ou les coordonnées, sinon la première du document. */
    static Optional<String> city(List<Sections.Line> lines) {
        List<Sections.Line> preferred = new ArrayList<>(lines.stream()
                .filter(l -> l.kind() == Sections.Kind.HEADER || l.kind() == Sections.Kind.OTHER)
                .toList());
        preferred.addAll(lines.stream().limit(25).toList());
        for (Sections.Line line : preferred) {
            Matcher m = CITY.matcher(line.folded());
            if (m.find()) {
                return Optional.of(CITIES.get(m.group()));
            }
        }
        return Optional.empty();
    }

    /**
     * Une ligne du début faite de deux à quatre mots capitalisés qui n'est ni un titre ni un métier.
     * Sinon (mise en page à colonnes), la ligne ailleurs dans le CV qui correspond à l'adresse e-mail.
     */
    static Optional<Name> name(List<Sections.Line> lines, Referential referential, String email) {
        int seen = 0;
        for (int i = 0; i < lines.size() && seen < 8; i++) {
            if (!lines.get(i).isBlank()) {
                seen++;
                Optional<Name> name = name(i, lines.get(i).text().strip(), referential);
                if (name.isPresent()) {
                    return name;
                }
            }
        }
        if (email == null) {
            return Optional.empty();
        }
        String address = letters(email.substring(0, email.indexOf('@')));
        for (int i = 0; i < lines.size(); i++) {
            Optional<Name> name = name(i, lines.get(i).text().strip(), referential);
            if (name.isPresent() && matches(address, name.get())) {
                return name;
            }
        }
        return Optional.empty();
    }

    private static String letters(String text) {
        return TextFolding.fold(text).replaceAll("[^\\p{L}]", "");
    }

    /** « rachid.ouali » ou « r.ouali » pour Rachid Ouali. */
    private static boolean matches(String address, Name name) {
        String first = letters(name.first());
        String last = letters(name.last());
        return last.length() >= 3 && address.contains(last)
                && (address.contains(first) || first.length() > 0 && address.startsWith(first.substring(0, 1)));
    }

    private static Optional<Name> name(int index, String line, Referential referential) {
        if (line.length() > 50 || Sections.isTitle(line) || referential.role(line).isPresent()) {
            return Optional.empty();
        }
        String folded = TextFolding.fold(line);
        if (NOT_A_NAME.matcher(folded).find() || CITY.matcher(folded).matches()) {
            return Optional.empty();
        }
        String[] words = line.split("\\s+");
        if (words.length < 2 || words.length > 4) {
            return Optional.empty();
        }
        for (String word : words) {
            if (!NAME_WORD.matcher(word).matches() || Character.isLowerCase(word.codePointAt(0))) {
                return Optional.empty();
            }
        }
        // Convention fréquente : le nom de famille en capitales, « Ahmed HALOUBI ».
        List<String> capitals = Arrays.stream(words).filter(Contacts::isAllCapitals).toList();
        List<String> others = Arrays.stream(words).filter(w -> !isAllCapitals(w)).toList();
        if (!capitals.isEmpty() && !others.isEmpty()) {
            return Optional.of(new Name(title(String.join(" ", others)), title(String.join(" ", capitals)), index));
        }
        return Optional.of(new Name(title(words[0]),
                title(String.join(" ", Arrays.copyOfRange(words, 1, words.length))), index));
    }

    private static boolean isAllCapitals(String word) {
        return word.length() > 1 && word.chars().anyMatch(Character::isUpperCase)
                && word.chars().noneMatch(Character::isLowerCase);
    }

    /** « EL IDRISSI » devient « El Idrissi » ; une casse déjà mixte est gardée. */
    private static String title(String name) {
        return Arrays.stream(name.split("(?<=[ '-])"))
                .map(part -> isAllCapitals(part.strip().replaceAll("['-]$", ""))
                        ? part.substring(0, 1) + part.substring(1).toLowerCase(Locale.FRENCH)
                        : part)
                .collect(Collectors.joining());
    }
}

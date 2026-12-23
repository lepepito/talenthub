package ma.talenthub.parsing;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Villes reconnues dans les CV et les offres, avec leurs écritures courantes. */
public final class Cities {

    private static final Map<String, String> NAMES = new LinkedHashMap<>();

    /** Agglomérations où l'on travaille dans une ville en habitant l'autre. */
    private static final List<Set<String>> AREAS = List.of(
            Set.of("Casablanca", "Mohammédia"),
            Set.of("Rabat", "Salé", "Témara", "Skhirat"));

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
            Arrays.stream(names).forEach(n -> NAMES.put(TextFolding.key(n), names[0]));
        }
    }

    private static final Pattern CITY = Pattern.compile("(?<![\\p{L}])(?:" + NAMES.keySet().stream()
            .sorted((a, b) -> b.length() - a.length())
            .map(Pattern::quote)
            .collect(Collectors.joining("|")) + ")(?![\\p{L}])");

    private Cities() {
    }

    /** Première ville citée dans un texte déjà plié. */
    public static Optional<String> find(String folded) {
        Matcher m = CITY.matcher(folded);
        return m.find() ? Optional.of(NAMES.get(m.group())) : Optional.empty();
    }

    /** Vrai si le texte plié n'est qu'un nom de ville. */
    public static boolean isCity(String folded) {
        return CITY.matcher(folded).matches();
    }

    /** Nom usuel : « casa » ou « الدار البيضاء » désignent Casablanca ; une ville inconnue est gardée. */
    public static String canonical(String city) {
        return NAMES.getOrDefault(TextFolding.key(city), city.strip());
    }

    public static boolean same(String a, String b) {
        return TextFolding.key(canonical(a)).equals(TextFolding.key(canonical(b)));
    }

    public static boolean sameArea(String a, String b) {
        String first = canonical(a);
        String second = canonical(b);
        return AREAS.stream().anyMatch(area -> area.contains(first) && area.contains(second));
    }
}

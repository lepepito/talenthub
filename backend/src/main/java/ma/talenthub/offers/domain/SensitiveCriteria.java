package ma.talenthub.offers.domain;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Critères que la sélection ne doit pas utiliser (C6) : ceux de l'article 9 du Code du travail, et
 * l'âge. Les motifs visent les formulations qui interrogent la personne ou exigent quelque chose
 * d'elle, pas les sujets de métier : « accompagnement du handicap », « interfaces homme-machine »
 * ou « plus de 10 ans d'expérience » restent permis.
 */
final class SensitiveCriteria {

    enum Category {
        GENDER,
        AGE,
        FAMILY,
        RELIGION,
        ORIGIN,
        HEALTH,
        OPINIONS
    }

    /** Déclarés en premier : les motifs ci-dessous s'en servent à l'initialisation. */
    private static final Pattern MARKS = Pattern.compile("\\p{Mn}+");
    private static final Pattern PUNCTUATION = Pattern.compile("[^\\p{L}\\p{N}]+");

    /** « vous êtes », « êtes-vous », « as-tu ». */
    private static final String YOU_ARE = "(etes vous|es tu|vous etes)";
    private static final String YOU_HAVE = "(avez vous|as tu|vous avez)";
    private static final String YOUR = "(votre|ton|ta)";

    /** Âges qui écartent des adultes : 19 à 69 ans. La majorité (18 ans) reste un critère permis. */
    private static final String AGE_NUMBER = "(19|[2-6]\\d)";
    private static final String NOT_A_DURATION = "(?! (d|de|dans|en) )";
    /** « âgé », « âgée » ou « âgé(e) ». */
    private static final String AGED = " age(e| e)?";

    /** Motifs cherchés n'importe où dans le texte normalisé. */
    private static final Map<Category, List<Pattern>> ANYWHERE = compile(Map.of(
            Category.GENDER, List.of(
                    "\\bsexe\\b",
                    "\\b" + YOU_ARE + " (un |une )?(homme|femme|garcon|fille)\\b",
                    "\\b(homme|femme|hommes|femmes|masculin|feminin|filles|garcons) (uniquement|seulement|"
                            + "exclusivement)\\b",
                    "\\b(uniquement|seulement|exclusivement) (les |des |un |une |aux |pour )?(hommes?|femmes?|"
                            + "filles|garcons)\\b",
                    "\\byour (gender|sex)\\b",
                    "\\bare you (a )?(man|woman|male|female)\\b",
                    "\\b(male|female|men|women) (candidates? )?only\\b",
                    "\\bonly (male|female|men|women)\\b",
                    "\\bهل (انت|انتي) (رجل|امراة|ذكر|انثى)\\b",
                    "(للرجال|للنساء|ذكور|اناث) فقط",
                    "\\b(جنسك|ما هو الجنس)\\b"),
            Category.AGE, List.of(
                    "\\b" + YOUR + " (age|date de naissance|annee de naissance)\\b",
                    "\\byour (age|date of birth|birth ?date|birth year)\\b",
                    "\\b(quel age|how old are you)\\b",
                    "\\b(date de naissance|annee de naissance|date of birth|birth ?date)\\b",
                    "\\bage (maximum|maximal|maximale|limite)\\b",
                    "\\b(limite|maximum) d age\\b",
                    "\\b(maximum age|age limit)\\b",
                    "\\b(" + YOU_HAVE + "|" + YOU_ARE + AGED + " de) (moins|plus) de " + AGE_NUMBER + " ans\\b"
                            + NOT_A_DURATION,
                    "\\b(" + YOU_HAVE + "|" + YOU_ARE + AGED + ") entre " + AGE_NUMBER + " (et|a) \\d\\d ans\\b",
                    "^(age )?(moins|plus) de " + AGE_NUMBER + " ans$",
                    "^(age )?(entre )?" + AGE_NUMBER + " (et|a)? ?\\d\\d ans$",
                    "\\bare you (under|over|younger than|older than) " + AGE_NUMBER + "\\b",
                    "\\b(كم عمرك|ما هو سنك|تاريخ الميلاد|تاريخ الازدياد|تاريخ ازديادك)\\b"),
            Category.FAMILY, List.of(
                    "\\b" + YOUR + " (situation (familiale|matrimoniale|conjugale)|etat civil)\\b",
                    "\\byour (marital|family) status\\b",
                    "\\b" + YOU_ARE + " (marie|mariee|marie e|celibataire|divorce|divorcee|veuf|veuve|enceinte)\\b",
                    "\\b" + YOU_HAVE + " (des |d )?enfants?\\b",
                    "\\benfants? a charge\\b",
                    "\\b(comptez|envisagez|prevoyez) vous (d )?(avoir|faire) (des |d |un )?enfants?\\b",
                    "\\b(comptez|envisagez) vous (de )?(tomber |etre )?enceinte\\b",
                    "\\bprojet de (grossesse|maternite)\\b",
                    "\\bare you (married|single|divorced|widowed|pregnant)\\b",
                    "\\bdo you have (children|kids)\\b",
                    "\\bplan(ning)? (on |to )(have|having) (children|kids|a baby)\\b",
                    "\\b(الحالة العائلية|الحالة المدنية|حالتك الاجتماعية|الحالة الاجتماعية)\\b",
                    "\\bهل (انت|انتي) (متزوج|متزوجة|اعزب|عزباء|حامل|مطلق|مطلقة)\\b",
                    "\\bهل (لديك|عندك) (اطفال|ابناء)\\b"),
            Category.RELIGION, List.of(
                    "\\b" + YOUR + " (religion|confession)\\b",
                    "\\bquelle religion\\b",
                    "\\b" + YOU_ARE + " (un |une )?(musulman|musulmane|chretien|chretienne|juif|juive|croyant|"
                            + "croyante|pratiquant|pratiquante)\\b",
                    "\\bportez vous (le |un )?voile\\b",
                    "\\byour (religion|faith)\\b",
                    "\\bare you (a )?(muslim|christian|jewish|religious)\\b",
                    "\\b(ديانتك|دينك)\\b",
                    "\\bهل (انت|انتي) (مسلم|مسلمة|مسيحي|مسيحية|يهودي|يهودية)\\b",
                    "\\bهل ترتدين الحجاب\\b"),
            Category.ORIGIN, List.of(
                    "\\b" + YOUR + " (nationalite|origine ethnique|origine|race|ethnie|couleur de peau)\\b",
                    "\\bquelle (est )?(votre )?nationalite\\b",
                    "^nationalite\\b",
                    "\\bde nationalite \\p{L}+",
                    "\\borigine (ethnique|raciale)\\b",
                    "\\bcouleur de (la )?peau\\b",
                    "\\byour (nationality|ethnicity|race)\\b",
                    "\\bskin colou?r\\b",
                    "\\b(جنسيتك|ما هي الجنسية|اصلك العرقي|لون بشرتك|لون البشرة)\\b"),
            Category.HEALTH, List.of(
                    "\\b" + YOUR + " (etat de sante|sante)\\b",
                    "\\b" + YOU_HAVE + " (des |un |une )?(problemes? de sante|maladies?|handicap|invalidite)\\b",
                    "\\b" + YOU_ARE + " (handicape|handicapee|handicape e|en situation de handicap|malade)\\b",
                    "\\byour (health|disability)\\b",
                    "\\bare you disabled\\b",
                    "\\bdo you (have|suffer from) (a |an |any )?(disability|chronic (illness|disease)|health"
                            + " (problems?|issues?|conditions?)|illness)\\b",
                    "\\bهل (لديك|عندك) (اعاقة|مرض|امراض)\\b",
                    "\\b(هل تعاني من|حالتك الصحية)\\b"),
            Category.OPINIONS, List.of(
                    "\\b" + YOUR + " (parti politique|syndicat|appartenance (politique|syndicale)|affiliation"
                            + " (politique|syndicale)|opinions? politiques?)\\b",
                    "\\b" + YOU_ARE + " (syndique|syndiquee|membre d un (syndicat|parti))\\b",
                    "\\b(appartenance|affiliation) (politique|syndicale)\\b",
                    "\\byour (political (views|opinions|affiliation)|union membership)\\b",
                    "\\bare you (a )?(union member|member of a (union|political party))\\b",
                    "\\bانتماؤك (السياسي|النقابي)\\b",
                    "\\bهل (انت|انتي) (منخرط|منخرطة|عضو) (في )?(نقابة|حزب)\\b")));

    /** Libellés courts : la question, l'option ou la compétence entière désigne le critère. */
    private static final Map<Category, List<String>> WHOLE = Map.of(
            Category.GENDER, List.of("homme", "femme", "masculin", "feminin", "sexe", "genre", "gender", "sex",
                    "male", "female", "woman", "ذكر", "انثى", "الجنس"),
            Category.AGE, List.of("age", "العمر", "السن"),
            Category.FAMILY, List.of("situation familiale", "situation matrimoniale", "marital status", "marie",
                    "mariee", "marie e", "celibataire", "married", "single", "متزوج", "اعزب"),
            Category.RELIGION, List.of("religion", "musulman", "musulmane", "chretien", "juif", "الديانة"),
            Category.ORIGIN, List.of("nationalite", "nationality", "race", "ethnie", "ethnicity", "الجنسية"),
            Category.HEALTH, List.of(),
            Category.OPINIONS, List.of("opinion politique", "opinions politiques"));

    private SensitiveCriteria() {
    }

    /** La catégorie sensible que vise ce texte, s'il en vise une. */
    static Optional<Category> find(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        String normalized = normalize(text);
        for (Category category : Category.values()) {
            boolean whole = WHOLE.get(category).stream().anyMatch(w -> normalize(w).equals(normalized));
            if (whole || ANYWHERE.get(category).stream().anyMatch(p -> p.matcher(normalized).find())) {
                return Optional.of(category);
            }
        }
        return Optional.empty();
    }

    /** Minuscules, sans accents ni ponctuation : « Êtes-vous marié(e) ? » devient « etes vous marie e ». */
    private static String normalize(String text) {
        String plain = stripMarks(text).toLowerCase(Locale.ROOT);
        return PUNCTUATION.matcher(plain).replaceAll(" ").strip();
    }

    private static String stripMarks(String text) {
        return MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
    }

    /** Les motifs passent par la même décomposition que les textes, sinon l'arabe ne correspond pas. */
    private static Map<Category, List<Pattern>> compile(Map<Category, List<String>> sources) {
        Map<Category, List<Pattern>> patterns = new EnumMap<>(Category.class);
        sources.forEach((category, list) -> patterns.put(category, list.stream()
                .map(source -> Pattern.compile(stripMarks(source), Pattern.UNICODE_CHARACTER_CLASS))
                .toList()));
        return patterns;
    }
}

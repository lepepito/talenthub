package ma.talenthub.parsing.domain;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.Gendered;
import ma.talenthub.parsing.Referential;
import ma.talenthub.parsing.TextFolding;
import org.springframework.stereotype.Component;

/**
 * Lecture structurée du texte d'un CV par des règles explicites : rubriques, périodes, mots-clés et
 * référentiel. Ce qui n'est pas trouvé reste vide, rien n'est deviné.
 */
@Component
class CvParser {

    /** À incrémenter quand les règles changent : les anciennes analyses restent identifiables. */
    static final int VERSION = 3;

    private static final Pattern INTERNSHIP = Pattern.compile(
            "(?<![\\p{L}])(?:stage|stagiaire|intern|internship|pfe|pfa|projet de fin|تدريب|متدرب)(?![\\p{L}])");

    private static final Pattern STATED_EXPERIENCE = Pattern.compile(
            "(?<!\\d)(\\d{1,2})\\s*\\+?\\s*(?:ans|annees|years|yrs|سنوات|سنه|سنة)\\s*(?:d'|de |of |من )?\\s*(?:experience|الخبرة|خبرة)"
                    + "|(?:experience|خبرة)\\s*(?:de |of |:)?\\s*(\\d{1,2})\\s*\\+?\\s*(?:ans|annees|years|سنوات)");

    /** Du plus élevé au plus bas : « bac+5 » doit être reconnu avant « bac ». */
    private static final Map<EducationLevel, Pattern> LEVELS = new LinkedHashMap<>();

    static {
        level(EducationLevel.DOCTORATE, "doctorat|bac\\s?\\+\\s?8|phd|ph\\.d|these de doctorat|doctorate|دكتوراه");
        level(EducationLevel.BAC5, "master|mastere|msc|m\\.sc|mba|bac\\s?\\+\\s?5|cycle d?'?ingenieur|cycle ingenieur"
                + "|diplome d'ingenieur|ingenieur d'etat|eleve ingenieur|engineering degree|master's|ماستر|الماستر"
                + "|مهندس دولة|دبلوم مهندس");
        level(EducationLevel.BAC3, "licence|bachelor|bac\\s?\\+\\s?[34]|lp |الإجازة|إجازة");
        level(EducationLevel.BAC2, "dut|bts|deug|deust|bac\\s?\\+\\s?2|technicien specialise|cycle preparatoire"
                + "|classes preparatoires|cpge|associate degree|دبلوم تقني");
        level(EducationLevel.BAC, "baccalaureat|baccalaureate|bac|high school|البكالوريا|الباكالوريا");
    }

    private static void level(EducationLevel level, String words) {
        LEVELS.put(level, Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + TextFolding.fold(words) + ")(?![\\p{L}\\p{N}])"));
    }

    private static final Map<String, Pattern> LANGUAGES = new LinkedHashMap<>();

    static {
        language("ar", "arabe|arabic|العربية");
        language("fr", "francais|french|الفرنسية");
        language("en", "anglais|english|الإنجليزية|الانجليزية");
        language("es", "espagnol|spanish|español|الإسبانية");
        language("de", "allemand|german|deutsch|الألمانية");
        language("it", "italien|italian|الإيطالية");
        language("zh", "chinois|mandarin|chinese|الصينية");
        language("pt", "portugais|portuguese");
        language("tr", "turc|turkish|التركية");
        language("zg", "amazigh|tamazight|berbere|الأمازيغية");
    }

    private static void language(String code, String words) {
        LANGUAGES.put(code, Pattern.compile("(?<![\\p{L}])(?:" + TextFolding.fold(words) + ")(?![\\p{L}])"));
    }

    private static final Map<LanguageLevel, Pattern> PROFICIENCY = new LinkedHashMap<>();

    static {
        proficiency(LanguageLevel.NATIVE, "langue maternelle|maternelle|maternel|natif|native|mother tongue|اللغة الأم|لغة الأم");
        proficiency(LanguageLevel.C2, "c2|bilingue|bilingual|maitrise parfaite|parfaitement");
        proficiency(LanguageLevel.C1, "c1|courant|couramment|fluent|fluently|avance|advanced|excellent|ممتاز|بطلاقة|طلاقة");
        proficiency(LanguageLevel.B2, "b2|professionnel|professional|bon niveau|upper intermediate|good|maitrise|جيد جدا");
        proficiency(LanguageLevel.B1, "b1|intermediaire|intermediate|moyen|niveau scolaire|جيد|متوسط");
        proficiency(LanguageLevel.A2, "a2|notions|elementaire|elementary|basic|scolaire|مبتدئ");
        proficiency(LanguageLevel.A1, "a1|debutant|beginner");
    }

    private static void proficiency(LanguageLevel level, String words) {
        PROFICIENCY.put(level,
                Pattern.compile("(?<![\\p{L}\\p{N}])(?:" + TextFolding.fold(words) + ")(?![\\p{L}\\p{N}])"));
    }

    private final Referential referential;

    CvParser(Referential referential) {
        this.referential = referential;
    }

    CvProfile parse(String text, YearMonth now) {
        List<Sections.Line> lines = Sections.split(text);
        List<int[]> skillSections = lines.stream()
                .filter(l -> l.kind() == Sections.Kind.SKILLS)
                .map(l -> new int[] {l.start(), l.end()})
                .toList();
        List<CvProfile.SkillMention> skills = referential.find(text, skillSections).stream()
                .map(m -> new CvProfile.SkillMention(m.skill().id(), m.skill().name(), m.term(), m.start(), m.end(),
                        m.basic()))
                .toList();

        Career career = career(lines, now);
        List<CvProfile.Education> education = education(lines, now);
        EducationLevel level = education.stream()
                .map(e -> e.ongoing() ? previous(e.level()) : e.level())
                .filter(l -> l != EducationLevel.NONE)
                .max(Comparator.naturalOrder())
                .orElse(null);

        String email = Contacts.email(text).orElse(null);
        Contacts.Name name = Contacts.name(lines, referential, email).orElse(null);
        return new CvProfile(name == null ? null : name.first(), name == null ? null : name.last(), email,
                Contacts.phone(text).orElse(null), Contacts.city(lines).orElse(null),
                headline(lines, name).orElse(null), career.months(), career.internshipMonths(), level,
                career.experiences(), education, skills, languages(lines));
    }

    private static final Pattern HEADLINE_SEPARATOR = Pattern.compile("\\s*(?:[|•·—–]| - )\\s*");

    /** L'intitulé de métier sous le nom, sinon dans l'en-tête ou le profil. */
    private Optional<String> headline(List<Sections.Line> lines, Contacts.Name name) {
        Stream<Sections.Line> underName = name == null ? Stream.of() : lines.stream()
                .skip(name.line() + 1L)
                .filter(l -> !l.isBlank())
                .limit(2);
        Stream<Sections.Line> intro = lines.stream()
                .filter(l -> l.kind() == Sections.Kind.HEADER || l.kind() == Sections.Kind.SUMMARY)
                .filter(l -> !l.isBlank())
                .limit(12);
        return Stream.concat(underName, intro)
                .flatMap(l -> HEADLINE_SEPARATOR.splitAsStream(l.text()))
                .map(String::strip)
                .filter(part -> part.length() <= 90 && part.indexOf('@') < 0 && part.chars().noneMatch(Character::isDigit))
                .filter(part -> referential.role(part).isPresent())
                .findFirst();
    }

    private record Career(List<CvProfile.Experience> experiences, Integer months, int internshipMonths) {
    }

    private Career career(List<Sections.Line> lines, YearMonth now) {
        boolean hasSection = lines.stream()
                .anyMatch(l -> l.kind() == Sections.Kind.EXPERIENCE || l.kind() == Sections.Kind.INTERNSHIPS);
        List<CvProfile.Experience> experiences = new ArrayList<>();
        List<DateRanges.Range> work = new ArrayList<>();
        List<DateRanges.Range> internships = new ArrayList<>();
        int previousEntry = -1;
        for (int i = 0; i < lines.size(); i++) {
            Sections.Line line = lines.get(i);
            // Sans rubrique « Expérience », les périodes hors formation et projets sont prises en compte.
            boolean inScope = hasSection
                    ? line.kind() == Sections.Kind.EXPERIENCE || line.kind() == Sections.Kind.INTERNSHIPS
                    : line.kind() == Sections.Kind.HEADER || line.kind() == Sections.Kind.SUMMARY;
            if (!inScope) {
                continue;
            }
            List<DateRanges.Range> ranges = DateRanges.find(line.folded(), now);
            if (ranges.isEmpty()) {
                continue;
            }
            DateRanges.Range range = ranges.getFirst();
            String[] heading = heading(lines, i, range, previousEntry);
            previousEntry = i;
            boolean internship = line.kind() == Sections.Kind.INTERNSHIPS
                    || INTERNSHIP.matcher(TextFolding.fold(String.join(" ", line.text(),
                            text(heading[0]), text(heading[1])))).find();
            (internship ? internships : work).add(range);
            experiences.add(new CvProfile.Experience(heading[0], heading[1], range.start().toString(),
                    range.end() == null ? null : range.end().toString(), range.months(), internship));
        }
        Integer months = statedMonths(lines);
        if (!experiences.isEmpty()) {
            int dated = DateRanges.totalMonths(work);
            months = months == null ? dated : Math.max(dated, months);
        }
        return new Career(experiences, months, DateRanges.totalMonths(internships));
    }

    /**
     * Intitulé et employeur d'une période : le reste de sa ligne s'il est parlant, sinon les lignes
     * qui la précèdent (mise en page sur plusieurs lignes).
     */
    private String[] heading(List<Sections.Line> lines, int index, DateRanges.Range range, int previousEntry) {
        String line = lines.get(index).text();
        String rest = strip(line.substring(0, range.from()) + " | " + line.substring(Math.min(range.to(), line.length())));
        String title = null;
        String organization = null;
        if (rest.codePoints().filter(Character::isLetter).count() >= 3) {
            String[] parts = split(rest);
            title = parts[0];
            organization = parts[1];
        } else {
            List<String> above = new ArrayList<>();
            for (int i = index - 1; i > previousEntry && i >= 0 && above.size() < 2; i--) {
                Sections.Line candidate = lines.get(i);
                if (candidate.title() || isBullet(candidate.text()) || candidate.text().length() > 80) {
                    break;
                }
                if (!candidate.isBlank()) {
                    above.addFirst(strip(candidate.text()));
                }
            }
            if (!above.isEmpty()) {
                // « Développeuse Java — Atos Maroc » : intitulé et employeur sur la même ligne.
                String[] parts = split(above.getLast());
                if (parts[1] == null && above.size() > 1) {
                    parts = new String[] {above.getFirst(), above.getLast()};
                }
                title = parts[0];
                organization = parts[1];
            }
        }
        if (title == null || organization == null) {
            String next = index + 1 < lines.size() ? lines.get(index + 1).text() : "";
            if (!next.isBlank() && next.length() <= 80 && !isBullet(next) && !lines.get(index + 1).title()
                    && DateRanges.find(TextFolding.fold(next), YearMonth.of(2100, 1)).isEmpty()) {
                if (title == null) {
                    title = strip(next);
                } else {
                    organization = strip(next);
                }
            }
        }
        // « CGI Maroc — Ingénieur logiciel », ou une ligne lue de droite à gauche : l'intitulé est la
        // partie qui nomme un métier.
        if (title != null && organization != null && referential.role(title).isEmpty()
                && referential.role(organization).isPresent()) {
            return new String[] {limit(organization), limit(title)};
        }
        return new String[] {limit(title), limit(organization)};
    }

    private static final Pattern HEADING_SEPARATOR = Pattern.compile("\\s*(?:\\||—|–| - | @ | chez | at | لدى | بشركة | في شركة |,)\\s*");

    /** Intitulé, puis employeur quand la ligne les réunit ; le reste (lieu, détails) est laissé. */
    private static String[] split(String heading) {
        String[] parts = HEADING_SEPARATOR.split(heading, 3);
        return new String[] {strip(parts[0]), parts.length > 1 ? strip(parts[1]) : null};
    }

    private static boolean isBullet(String line) {
        String stripped = line.strip();
        return !stripped.isEmpty() && "•▪●○◦-–*·➢►✓".indexOf(stripped.charAt(0)) >= 0;
    }

    private static String strip(String value) {
        String result = value.strip().replaceAll("^[\\s|,;:•▪●\\-–—()\\[\\]]+|[\\s|,;:•▪●\\-–—(\\[]+$", "");
        // Parenthèses vides laissées par une période retirée.
        return result.replaceAll("\\(\\s*[|]?\\s*\\)", "").strip();
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String limit(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.length() > 120 ? value.substring(0, 120) : value;
    }

    private static Integer statedMonths(List<Sections.Line> lines) {
        for (Sections.Line line : lines) {
            Matcher m = STATED_EXPERIENCE.matcher(line.folded());
            if (m.find()) {
                String years = m.group(1) != null ? m.group(1) : m.group(2);
                return Math.min(Integer.parseInt(years), 45) * 12;
            }
        }
        return null;
    }

    private List<CvProfile.Education> education(List<Sections.Line> lines, YearMonth now) {
        boolean hasSection = lines.stream().anyMatch(l -> l.kind() == Sections.Kind.EDUCATION);
        List<CvProfile.Education> result = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            Sections.Line line = lines.get(i);
            boolean inScope = hasSection ? line.kind() == Sections.Kind.EDUCATION
                    : line.kind() == Sections.Kind.HEADER || line.kind() == Sections.Kind.SUMMARY;
            if (!inScope) {
                continue;
            }
            EducationLevel level = levelOf(line.folded());
            if (level == null) {
                continue;
            }
            result.add(new CvProfile.Education(limit(strip(line.text())), level, ongoing(lines, i, now)));
        }
        return result;
    }

    private static EducationLevel levelOf(String folded) {
        String neutral = Gendered.neutral(folded);
        return LEVELS.entrySet().stream()
                .filter(e -> e.getValue().matcher(neutral).find())
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /** La formation est en cours si sa période, sur sa ligne ou une ligne voisine, n'est pas finie. */
    private static boolean ongoing(List<Sections.Line> lines, int index, YearMonth now) {
        for (int offset : new int[] {0, 1, -1}) {
            int i = index + offset;
            if (i < 0 || i >= lines.size() || offset != 0 && levelOf(lines.get(i).folded()) != null) {
                continue;
            }
            List<DateRanges.Range> ranges = DateRanges.find(lines.get(i).folded(), now);
            if (!ranges.isEmpty()) {
                return !isOver(ranges.getFirst(), now);
            }
        }
        String folded = lines.get(index).folded();
        return folded.contains("en cours") || folded.contains("ongoing") || folded.contains("in progress");
    }

    /** Une année universitaire « 2025 – 2026 » se termine à l'été, pas en janvier. */
    private static boolean isOver(DateRanges.Range range, YearMonth now) {
        if (range.end() == null) {
            return false;
        }
        if (range.yearOnly()) {
            return range.end().getYear() < now.getYear()
                    || range.end().getYear() == now.getYear() && now.getMonthValue() >= 7;
        }
        return !range.end().isAfter(now);
    }

    private static EducationLevel previous(EducationLevel level) {
        return level == EducationLevel.NONE ? level : EducationLevel.values()[level.ordinal() - 1];
    }

    /** Sépare « Anglais courant, notions d'espagnol » : le niveau peut précéder ou suivre la langue. */
    private static final Pattern LANGUAGE_SEPARATOR = Pattern.compile("[,;•|/،]| et | and | و ");

    private record Mention(String code, int start, int end) {
    }

    private static List<CvProfile.LanguageSkill> languages(List<Sections.Line> lines) {
        boolean hasSection = lines.stream().anyMatch(l -> l.kind() == Sections.Kind.LANGUAGES);
        Map<String, LanguageLevel> found = new LinkedHashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            Sections.Line line = lines.get(i);
            if (hasSection && line.kind() != Sections.Kind.LANGUAGES) {
                continue;
            }
            String[] segments = LANGUAGE_SEPARATOR.split(TextFolding.fold(line.content()));
            for (int s = 0; s < segments.length; s++) {
                List<Mention> mentions = mentions(segments[s]);
                for (int j = 0; j < mentions.size(); j++) {
                    Mention mention = mentions.get(j);
                    int next = j + 1 < mentions.size() ? mentions.get(j + 1).start() : segments[s].length();
                    LanguageLevel level = mentions.size() == 1 ? proficiencyOf(segments[s])
                            : proficiencyOf(segments[s].substring(mention.end(), next));
                    if (level == null && mentions.size() > 1 && mentions.getFirst().start() > 0) {
                        // « Bilingue français-arabe » : le niveau, placé devant, vaut pour toutes.
                        level = proficiencyOf(segments[s].substring(0, mentions.getFirst().start()));
                    }
                    if (level == null && s + 1 < segments.length && mentions(segments[s + 1]).isEmpty()) {
                        // « Anglais, niveau avancé ».
                        level = proficiencyOf(segments[s + 1]);
                    }
                    if (level == null && hasSection && segments.length == 1 && mentions.size() == 1
                            && i + 1 < lines.size() && mentions(lines.get(i + 1).folded()).isEmpty()) {
                        // La langue sur une ligne, le niveau sur la suivante.
                        level = proficiencyOf(lines.get(i + 1).folded());
                    }
                    // Hors rubrique « Langues », une langue citée sans niveau n'est pas retenue.
                    if (level != null || hasSection) {
                        LanguageLevel known = found.get(mention.code());
                        if (!found.containsKey(mention.code())
                                || level != null && (known == null || level.compareTo(known) > 0)) {
                            found.put(mention.code(), level);
                        }
                    }
                }
            }
        }
        return found.entrySet().stream()
                .map(e -> new CvProfile.LanguageSkill(e.getKey(), e.getValue()))
                .toList();
    }

    private static List<Mention> mentions(String folded) {
        List<Mention> mentions = new ArrayList<>();
        LANGUAGES.forEach((code, pattern) -> {
            Matcher m = pattern.matcher(folded);
            if (m.find()) {
                mentions.add(new Mention(code, m.start(), m.end()));
            }
        });
        mentions.sort(Comparator.comparingInt(Mention::start));
        return mentions;
    }

    private static LanguageLevel proficiencyOf(String folded) {
        String neutral = Gendered.neutral(folded);
        return PROFICIENCY.entrySet().stream()
                .filter(e -> e.getValue().matcher(neutral).find())
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }
}

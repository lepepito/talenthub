package ma.talenthub.parsing.domain;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.talenthub.parsing.TextFolding;

/** Découpage d'un CV en rubriques, repérées par leurs titres en français, anglais ou arabe. */
final class Sections {

    enum Kind {
        /** Avant le premier titre : identité et coordonnées, le plus souvent. */
        HEADER, SUMMARY, EXPERIENCE, INTERNSHIPS, EDUCATION, SKILLS, LANGUAGES, PROJECTS, OTHER
    }

    /**
     * @param content texte utile de la ligne : ce qui suit le « : » d'un titre, la ligne sinon
     * @param start   position de la ligne dans le texte du CV
     */
    record Line(String text, String folded, String content, int start, Kind kind, boolean title) {

        int end() {
            return start + text.length();
        }

        boolean isBlank() {
            return text.isBlank();
        }
    }

    private static final Map<Kind, Set<String>> TITLES = new EnumMap<>(Kind.class);

    static {
        titles(Kind.SUMMARY, "profil", "profil professionnel", "profile", "a propos", "a propos de moi", "about",
                "about me", "summary", "professional summary", "resume", "objectif", "objectif professionnel",
                "نبذة", "نبذة عني", "الملف الشخصي", "الهدف المهني");
        titles(Kind.EXPERIENCE, "experience", "experiences", "experience professionnelle",
                "experiences professionnelles", "parcours professionnel", "experience de travail", "emplois",
                "experiences et stages", "experience et stages", "stages et experiences",
                "experiences professionnelles et stages", "work experience", "professional experience", "employment",
                "employment history", "work history", "الخبرة", "الخبرات", "الخبرة المهنية", "الخبرات المهنية",
                "التجربة المهنية", "التجارب المهنية", "الخبرة العملية");
        titles(Kind.INTERNSHIPS, "stage", "stages", "stages professionnels", "stages realises", "internship",
                "internships", "internship experience", "التداريب", "التدريبات");
        titles(Kind.EDUCATION, "formation", "formations", "formation academique", "formations academiques",
                "education", "etudes", "parcours academique", "parcours scolaire", "cursus", "cursus academique",
                "cursus universitaire", "diplomes", "diplomes et formations", "formation et diplomes",
                "formations et diplomes", "academic background", "academic history", "qualifications", "التعليم",
                "التكوين", "الدراسة", "المؤهلات", "المؤهلات العلمية", "الشهادات", "الدبلومات", "المسار الدراسي",
                "المسار الأكاديمي");
        titles(Kind.SKILLS, "competences", "competence", "competences techniques", "competences informatiques",
                "competences cles", "competences et outils", "competences professionnelles",
                "competences et technologies", "savoir faire", "connaissances", "connaissances techniques",
                "connaissances informatiques", "outils", "outils et technologies", "technologies",
                "technologies et outils", "langages et technologies", "stack technique", "informatique", "skills",
                "technical skills", "key skills", "hard skills", "core skills", "skills and tools", "tools",
                "المهارات", "المهارات التقنية", "المهارات المهنية", "الكفاءات", "المعارف");
        titles(Kind.LANGUAGES, "langues", "langue", "competences linguistiques", "languages", "language skills",
                "اللغات", "المهارات اللغوية");
        titles(Kind.PROJECTS, "projets", "projets academiques", "projets personnels", "projets realises",
                "realisations", "projects", "academic projects", "personal projects", "selected projects",
                "المشاريع", "المشاريع الأكاديمية");
        titles(Kind.OTHER, "centres d'interet", "centre d'interet", "loisirs", "hobbies", "interests",
                "certifications", "certificats", "certificates", "certification", "references", "contact", "contacts",
                "coordonnees", "informations personnelles", "personal information", "personal details", "divers",
                "engagement associatif", "vie associative", "activites parascolaires", "activites",
                "extracurricular activities", "volunteering", "benevolat", "distinctions", "awards", "publications",
                "الهوايات", "الاهتمامات", "معلومات شخصية", "معلومات الاتصال", "الأنشطة الجمعوية");
    }

    private Sections() {
    }

    private static void titles(Kind kind, String... phrases) {
        TITLES.put(kind, Stream.of(phrases).map(Sections::normalize).collect(Collectors.toSet()));
    }

    static List<Line> split(String text) {
        List<Line> lines = new ArrayList<>();
        Kind current = Kind.HEADER;
        int offset = 0;
        for (String raw : text.split("\n", -1)) {
            String folded = TextFolding.fold(raw);
            Kind title = null;
            String content = raw;
            int colon = colon(raw);
            if (colon > 0) {
                title = kindOf(folded.substring(0, colon));
                if (title != null) {
                    content = raw.substring(colon + 1).strip();
                }
            }
            if (title == null) {
                title = kindOf(folded);
                if (title != null) {
                    content = "";
                }
            }
            if (title != null) {
                current = title;
            }
            lines.add(new Line(raw, folded, content, offset, current, title != null));
            offset += raw.length() + 1;
        }
        return lines;
    }

    /** Vrai si la ligne est un titre de rubrique connu. */
    static boolean isTitle(String line) {
        return kindOf(TextFolding.fold(line)) != null;
    }

    private static int colon(String line) {
        int colon = line.indexOf(':');
        return colon >= 0 ? colon : line.indexOf('：');
    }

    private static Kind kindOf(String folded) {
        if (folded.length() > 45) {
            return null;
        }
        String phrase = normalize(folded);
        if (phrase.isEmpty()) {
            return null;
        }
        return TITLES.entrySet().stream()
                .filter(e -> e.getValue().contains(phrase))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }

    /** Sans puces, traits ni chiffres décoratifs, « & » lu « et ». */
    private static String normalize(String phrase) {
        return TextFolding.fold(phrase)
                .replace("&", " et ")
                .replaceAll("[^\\p{L}' ]+", " ")
                .replaceAll("\\s+", " ")
                .strip();
    }
}

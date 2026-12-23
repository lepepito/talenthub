package ma.talenthub.pertinence;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Jeu de CV annotés, synthétique et reproductible : même graine et même date, mêmes parcours, mêmes
 * documents, mêmes étiquettes.
 *
 * <p>Chaque personne est d'abord tirée comme un parcours (métier, années, compétences, langues,
 * prétentions) ; le CV est ensuite rédigé à partir de ce parcours, avec des mises en page et des
 * formulations variées. L'étiquette « à retenir » vient du parcours, jamais de ce que le logiciel lit
 * ou calcule.
 */
final class CvCorpus {

    /** Métier réellement exercé, avec sa part dans le jeu (sur 100). */
    enum Track {
        JAVA_BACKEND(18), FULLSTACK_JAVA(8), JAVA_EE(4), KOTLIN(3), PHP(8), DOTNET(7), PYTHON_DATA(8), NODE(6),
        FRONTEND(10), MOBILE(5), DEVOPS(5), QA(4), NON_IT(8), STUDENT(6);

        final int share;

        Track(int share) {
            this.share = share;
        }
    }

    enum Format {
        PDF, DOCX, PNG
    }

    /** {@code end} vaut {@code null} pour un poste en cours. */
    record Position(String title, String company, YearMonth start, YearMonth end, List<String> bullets,
            boolean internship) {
    }

    record Diploma(String label, String school, int from, int to) {
    }

    /** Une partie du CV ; {@code title} vaut {@code null} pour l'en-tête. */
    record Block(String title, List<String> lines) {
    }

    /**
     * Une personne et la manière dont son CV est écrit.
     *
     * @param months    expérience professionnelle réelle, stages exclus
     * @param skills    compétences réellement pratiquées
     * @param french    niveau de français (A1 à C2)
     * @param language  langue dans laquelle le CV est écrit (fr, en ou ar)
     * @param layout    mise en page (0 à 3 ; 3 = deux colonnes)
     * @param cv        le texte du CV, tel qu'il sera mis en forme
     */
    record Person(int number, String firstName, String lastName, String email, String phone, String city,
            Track track, int months, List<String> skills, String french, int expectedSalary, String language,
            Format format, int layout, List<Block> cv) {

        String slug() {
            return "cv-%03d".formatted(number);
        }
    }

    record Verdict(boolean retained, String reason) {
    }

    static final int SALARY_MAX = 18_000;

    private static final List<String> LEVELS = List.of("A1", "A2", "B1", "B2", "C1", "C2");

    /**
     * La grille d'un recruteur pour « Développeur Java Spring Boot » (Casablanca, hybride, 18 000 DH au
     * plus) : un parcours Java côté serveur, au moins deux ans de métier, un français professionnel et
     * des prétentions dans le budget à 10 % près. Un développeur Kotlin d'au moins trois ans sur Spring
     * compte aussi ; un développeur Java EE seulement s'il a pratiqué Spring. La ville ne joue pas : le
     * poste est ouvert à la mobilité.
     */
    static Verdict judge(Person p) {
        boolean spring = p.skills().contains("spring-boot") || p.skills().contains("spring");
        boolean track = switch (p.track()) {
            case JAVA_BACKEND, FULLSTACK_JAVA -> true;
            case JAVA_EE, KOTLIN -> spring;
            default -> false;
        };
        int years = p.track() == Track.KOTLIN ? 3 : 2;
        if (!track) {
            return new Verdict(false, "pas un parcours Java/Spring côté serveur");
        }
        if (p.months() < years * 12) {
            return new Verdict(false, "moins de " + years + " ans de métier");
        }
        if (LEVELS.indexOf(p.french()) < LEVELS.indexOf("B2")) {
            return new Verdict(false, "français insuffisant");
        }
        if (p.expectedSalary() > SALARY_MAX * 11 / 10) {
            return new Verdict(false, "prétentions hors budget");
        }
        return new Verdict(true, "parcours Java/Spring confirmé");
    }

    private static final String[][] MEN = {{"Mohamed", "محمد"}, {"Youssef", "يوسف"}, {"Omar", "عمر"},
            {"Hamza", "حمزة"}, {"Anas", "أنس"}, {"Ayoub", "أيوب"}, {"Mehdi", "المهدي"}, {"Karim", "كريم"},
            {"Rachid", "رشيد"}, {"Amine", "أمين"}, {"Yassine", "ياسين"}, {"Reda", "رضا"}, {"Soufiane", "سفيان"},
            {"Zakaria", "زكرياء"}, {"Ismail", "إسماعيل"}, {"Nabil", "نبيل"}, {"Adil", "عادل"}, {"Khalid", "خالد"},
            {"Hicham", "هشام"}, {"Badr", "بدر"}};

    private static final String[][] WOMEN = {{"Salma", "سلمى"}, {"Khadija", "خديجة"}, {"Imane", "إيمان"},
            {"Hajar", "هاجر"}, {"Meryem", "مريم"}, {"Zineb", "زينب"}, {"Sara", "سارة"}, {"Nada", "ندى"},
            {"Yasmine", "ياسمين"}, {"Houda", "هدى"}, {"Asmae", "أسماء"}, {"Oumaima", "أميمة"},
            {"Chaimae", "شيماء"}, {"Ghita", "غيثة"}, {"Kawtar", "كوثر"}, {"Rim", "ريم"}, {"Safae", "صفاء"},
            {"Loubna", "لبنى"}};

    /** Pour le questionnaire d'équité du jeu de démonstration. */
    static boolean female(String firstName) {
        return Arrays.stream(WOMEN).anyMatch(name -> name[0].equals(firstName));
    }

    private static final String[][] LAST = {{"Alami", "العلمي"}, {"Benali", "بنعلي"}, {"El Idrissi", "الإدريسي"},
            {"Berrada", "برادة"}, {"Tazi", "التازي"}, {"Bennani", "بناني"}, {"Chraibi", "الشرايبي"},
            {"Fassi", "الفاسي"}, {"Bouzid", "بوزيد"}, {"Lahlou", "لحلو"}, {"Naciri", "الناصري"},
            {"Ouazzani", "الوزاني"}, {"Kettani", "الكتاني"}, {"Amrani", "العمراني"}, {"Sqalli", "الصقلي"},
            {"Mansouri", "المنصوري"}, {"Ziani", "الزياني"}, {"Mouline", "مولين"}, {"Cherkaoui", "الشرقاوي"},
            {"Filali", "الفيلالي"}, {"Haddad", "الحداد"}, {"Laraki", "العراقي"}, {"Mekouar", "مكوار"},
            {"Sefrioui", "الصفريوي"}, {"Touimi", "التويمي"}, {"Zniber", "الزنيبر"}};

    private static final String[] COMPANIES = {"Atlas Soft", "Sopra Steria Maroc", "CGI Maroc",
            "Capgemini Maroc", "HPS", "Involys", "M2M Group", "Intelcia", "Inwi", "Wafa Assurance",
            "Attijari Digital", "Nouveo Technologies", "Dataprotect", "Sofrecom Maroc", "Majorel",
            "Maroc Telecom", "OCP Maintenance Solutions", "Cires Technologies", "SQLI Maroc", "Xhub"};

    private static final String[] SCHOOLS = {"ENSA Safi", "ENSIAS Rabat", "EMI Rabat", "ENSA Kénitra",
            "ENSA Marrakech", "FST Mohammédia", "FST Settat", "EST Casablanca", "EST Salé",
            "Université Hassan II", "Université Ibn Tofail", "INPT Rabat"};

    private final Random random;
    private final YearMonth now;
    private final String emailDomain;

    private CvCorpus(long seed, YearMonth now, String emailDomain) {
        this.random = new Random(seed);
        this.now = now;
        this.emailDomain = emailDomain;
    }

    static List<Person> generate(long seed, int count, YearMonth now) {
        return generate(seed, count, now, "exemple.ma");
    }

    static List<Person> generate(long seed, int count, YearMonth now, String emailDomain) {
        CvCorpus corpus = new CvCorpus(seed, now, emailDomain);
        List<Track> tracks = corpus.tracks(count);
        List<Person> people = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            people.add(corpus.person(i + 1, tracks.get(i)));
        }
        return people;
    }

    /** Les métiers dans les proportions annoncées, puis mélangés. */
    private List<Track> tracks(int count) {
        List<Track> tracks = new ArrayList<>();
        int total = 0;
        for (Track track : Track.values()) {
            total += track.share;
            int until = Math.round(total * count / 100f);
            while (tracks.size() < until) {
                tracks.add(track);
            }
        }
        java.util.Collections.shuffle(tracks, random);
        return tracks;
    }

    private Person person(int number, Track track) {
        boolean female = chance(45);
        String[] first = female ? pick(WOMEN) : pick(MEN);
        String[] last = pick(LAST);
        String email = (first[0] + "." + last[0]).toLowerCase().replace(" ", "") + "." + number + "@" + emailDomain;
        String digits = "%08d".formatted(10_000_000 + number * 7919L % 89_000_000);
        String phone = chance(80) ? "06 " + digits.substring(0, 2) + " " + digits.substring(2, 4) + " "
                + digits.substring(4, 6) + " " + digits.substring(6) : "+212 6" + digits;
        String city = weighted("Casablanca", 45, "Rabat", 12, "Mohammédia", 6, "Salé", 4, "Marrakech", 8, "Fès", 6,
                "Tanger", 6, "Agadir", 4, "Kénitra", 4, "Safi", 3, "El Jadida", 2);

        int years = track == Track.STUDENT ? 0
                : Integer.parseInt(weighted("0", 10, "1", 15, "2", 15, "3", 15, "4", 11, "5", 10, "6", 8, "7", 6,
                        "8", 5, "10", 5));
        int months = years == 0 ? (track == Track.STUDENT ? 0 : random.nextInt(9)) : years * 12 + random.nextInt(7);

        String french = weighted("C2", 20, "C1", 45, "B2", 25, "B1", 8, "A2", 2);
        String english = weighted("C1", 20, "B2", 42, "B1", 25, "A2", 13);
        int salary = 7_000 + years * 1_500 + (int) (random.nextGaussian() * 1_200);
        if (chance(8)) {
            salary = salary * 3 / 2;
        }
        salary = Math.max(4_000, salary / 500 * 500);

        String language = weighted("fr", 65, "en", 20, "ar", 15);
        // Un PDF ne peut pas porter d'arabe mis en forme ici : ces CV sont en Word ou en image.
        Format format = language.equals("ar")
                ? Format.valueOf(weighted("DOCX", 70, "PNG", 30))
                : Format.valueOf(weighted("PDF", 70, "DOCX", 22, "PNG", 8));
        int layout = Integer.parseInt(weighted("0", 40, "1", 25, "2", 20, "3", 15));
        if (layout == 3 && format == Format.PNG) {
            layout = 0;
        }

        List<String> skills = skills(track);
        // Une compétence seulement étudiée, que le CV cite quand même : un recruteur ne la compte pas.
        boolean notion = !skills.contains("java") && track != Track.NON_IT && chance(15);
        List<Position> positions = positions(track, language, female, months, skills);
        List<Diploma> diplomas = diplomas(track, language, positions);
        String name = language.equals("ar") ? first[1] + " " + last[1]
                : first[0] + " " + (chance(30) ? last[0].toUpperCase() : last[0]);
        Writing writing = new Writing(track, language, female, name, email, phone, city, months, skills, notion,
                positions, diplomas, french, english, layout);
        return new Person(number, first[0], last[0], email, phone, city, track, months, skills, french, salary,
                language, format, layout, write(writing));
    }

    /** Ce qu'il faut savoir pour rédiger un CV. */
    private record Writing(Track track, String language, boolean female, String name, String email, String phone,
            String city, int months, List<String> skills, boolean notion, List<Position> positions,
            List<Diploma> diplomas, String french, String english, int layout) {

        String in(String fr, String en, String ar) {
            return language.equals("en") ? en : language.equals("ar") ? ar : fr;
        }
    }

    private List<Block> write(Writing w) {
        List<Block> blocks = new ArrayList<>();
        List<Position> jobs = w.positions().stream().filter(p -> !p.internship()).toList();
        List<Position> internships = w.positions().stream().filter(Position::internship).toList();
        boolean skillsSection = !chance(10);

        String headline = !jobs.isEmpty() ? jobs.getFirst().title()
                : title(w.track() == Track.STUDENT ? Track.STUDENT : w.track(), w.language(), w.female());
        if (chance(15) && w.skills().contains("spring-boot")) {
            headline += " | Spring Boot";
        }
        String country = w.in("Maroc", "Morocco", "المغرب");
        List<String> header = new ArrayList<>(List.of(w.name(), headline));
        if (chance(50)) {
            header.add(w.email() + " | " + w.phone() + " | " + w.city() + ", " + country);
        } else {
            header.addAll(List.of(w.email(), w.phone(), w.city() + ", " + country));
        }
        blocks.add(new Block(null, header));

        int years = w.months() / 12;
        boolean statesYears = years >= 2 && chance(40);
        // Sans rubrique de compétences, le profil nomme la pile principale, comme le ferait un vrai CV.
        if (statesYears || chance(25) || !skillsSection) {
            List<String> main = new ArrayList<>(w.skills().stream().limit(2).toList());
            // Spring, déterminant pour un poste Java, est nommé même sans rubrique de compétences.
            w.skills().stream().filter(k -> k.startsWith("spring") && !main.contains(k)).findFirst().ifPresent(main::add);
            String stack = main.stream().map(this::spell).reduce((a, b) -> a + w.in(" et ", " and ", " و ") + b)
                    .orElse("");
            List<String> summary = new ArrayList<>();
            if (statesYears) {
                summary.add(w.in(years + " ans d'expérience en développement, à la recherche d'un nouveau défi.",
                        years + " years of experience, looking for a new challenge.",
                        "خبرة " + years + " سنوات في تطوير البرمجيات، أبحث عن تحدٍّ جديد."));
            }
            if (!stack.isEmpty() && w.track() != Track.NON_IT) {
                summary.add(w.in("Je travaille principalement avec " + stack + ".", "I mainly work with " + stack + ".",
                        "أشتغل أساسا باستعمال " + stack + "."));
            }
            if (!summary.isEmpty()) {
                blocks.add(new Block(w.in(pick("Profil", "À propos"), pick("Profile", "Summary"), "نبذة عني"), summary));
            }
        }

        boolean separate = !internships.isEmpty() && chance(50);
        List<Position> listed = separate ? jobs : w.positions();
        if (!listed.isEmpty()) {
            int style = chance(70) ? w.layout() % 3 : random.nextInt(3);
            int dates = random.nextInt(4);
            blocks.add(new Block(w.in(pick("Expérience professionnelle", "Expériences professionnelles",
                    "Parcours professionnel", "Expérience"), pick("Work Experience", "Professional Experience",
                            "Experience"), pick("الخبرة المهنية", "التجربة المهنية", "الخبرات")),
                    entries(listed, w, style, dates)));
            if (separate) {
                blocks.add(new Block(w.in("Stages", "Internships", "التداريب"),
                        entries(internships, w, style, dates)));
            }
        }
        if (w.track() == Track.STUDENT) {
            String first = w.skills().isEmpty() ? "Java" : spell(w.skills().getFirst());
            blocks.add(new Block(w.in("Projets académiques", "Academic Projects", "المشاريع"), List.of(
                    w.in("Application de gestion de bibliothèque avec " + first,
                            "Library management application with " + first, "تطبيق لتدبير مكتبة باستعمال " + first),
                    w.in("Site web de réservation en équipe de quatre", "Booking website built by a team of four",
                            "موقع للحجز ضمن فريق من أربعة"))));
        }
        List<String> education = w.diplomas().stream()
                .map(d -> d.label() + " — " + d.school() + " (" + d.from() + " - " + d.to() + ")")
                .toList();
        blocks.add(new Block(w.in(pick("Formation", "Formations", "Diplômes"), "Education",
                pick("التكوين", "المؤهلات العلمية")), education));

        if (skillsSection) {
            blocks.add(new Block(w.in(pick("Compétences", "Compétences techniques", "Compétences informatiques"),
                    pick("Skills", "Technical Skills"), pick("المهارات", "المهارات التقنية")), skillLines(w)));
        }
        if (!chance(12)) {
            blocks.add(new Block(w.in("Langues", "Languages", "اللغات"), List.of(
                    spoken(w, w.in("Arabe", "Arabic", "العربية"), "N"),
                    spoken(w, w.in("Français", "French", "الفرنسية"), w.french()),
                    spoken(w, w.in("Anglais", "English", "الإنجليزية"), w.english()))));
        }
        if (chance(30)) {
            blocks.add(new Block(w.in("Centres d'intérêt", "Interests", "الهوايات"), List.of(
                    w.in("Football, lecture, bénévolat", "Football, reading, volunteering", "كرة القدم، القراءة"))));
        }
        return blocks;
    }

    private List<String> entries(List<Position> positions, Writing w, int style, int dates) {
        List<String> lines = new ArrayList<>();
        for (Position p : positions) {
            String period = period(p, w.language(), dates);
            switch (style) {
                case 0 -> {
                    lines.add(p.title() + " — " + p.company());
                    lines.add(period);
                }
                case 1 -> lines.add(period + " : " + p.title() + w.in(" chez ", " at ", " لدى ") + p.company());
                default -> lines.add(p.title() + ", " + p.company() + " (" + period + ")");
            }
            p.bullets().forEach(b -> lines.add("• " + b));
        }
        return lines;
    }

    private static final String[] FRENCH_MONTHS = {"janvier", "février", "mars", "avril", "mai", "juin", "juillet",
            "août", "septembre", "octobre", "novembre", "décembre"};
    private static final String[] FRENCH_SHORT = {"janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août",
            "sept.", "oct.", "nov.", "déc."};
    private static final String[] ENGLISH_MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep",
            "Oct", "Nov", "Dec"};
    /** Les noms de mois en usage au Maroc. */
    private static final String[] ARABIC_MONTHS = {"يناير", "فبراير", "مارس", "أبريل", "ماي", "يونيو", "يوليوز",
            "غشت", "شتنبر", "أكتوبر", "نونبر", "دجنبر"};

    private static String period(Position p, String language, int style) {
        String open = switch (language) {
            case "en" -> "Present";
            case "ar" -> "حتى الآن";
            default -> style == 2 ? "aujourd'hui" : "présent";
        };
        String from = month(p.start(), language, style);
        if (p.end() == null) {
            if (style == 3) {
                String since = language.equals("en") ? "Since " : language.equals("ar") ? "منذ " : "Depuis ";
                return since + month(p.start(), language, 1);
            }
            return from + " - " + open;
        }
        return from + (style == 0 ? " - " : " – ") + month(p.end(), language, style);
    }

    private static String month(YearMonth value, String language, int style) {
        int m = value.getMonthValue() - 1;
        if (style == 0) {
            return "%02d/%d".formatted(m + 1, value.getYear());
        }
        String name = switch (language) {
            case "en" -> ENGLISH_MONTHS[m];
            case "ar" -> ARABIC_MONTHS[m];
            default -> style == 2 ? FRENCH_SHORT[m] : FRENCH_MONTHS[m];
        };
        return name + " " + value.getYear();
    }

    private List<String> skillLines(Writing w) {
        List<String> names = w.skills().stream().map(this::spell).toList();
        List<String> lines = new ArrayList<>();
        if (!names.isEmpty()) {
            switch (random.nextInt(3)) {
                case 0 -> lines.add(String.join(", ", names));
                case 1 -> names.forEach(n -> lines.add("• " + n));
                default -> {
                    int half = (names.size() + 1) / 2;
                    lines.add(w.in("Langages et frameworks : ", "Languages and frameworks: ", "اللغات وأطر العمل: ")
                            + String.join(", ", names.subList(0, half)));
                    if (half < names.size()) {
                        lines.add(w.in("Outils : ", "Tools: ", "الأدوات: ")
                                + String.join(", ", names.subList(half, names.size())));
                    }
                }
            }
        }
        if (w.notion()) {
            lines.add(w.in("Notions : Java", "Basic knowledge: Java", "معرفة أولية: Java"));
        }
        return lines;
    }

    private String spoken(Writing w, String name, String level) {
        String words = switch (level) {
            case "N" -> w.in("langue maternelle", "native", "اللغة الأم");
            case "A2" -> w.in("notions", "basic", "مبتدئ");
            case "B1" -> w.in("intermédiaire", "intermediate", "متوسط");
            case "B2" -> w.in("bon niveau", "professional working proficiency", "جيد جدا");
            case "C1" -> w.in("courant", "fluent", "بطلاقة");
            default -> w.in("bilingue", "bilingual", "ممتاز");
        };
        // Certains CV donnent le niveau européen plutôt qu'un mot.
        if (!level.equals("N") && chance(30)) {
            words = level;
        }
        return name + w.in(" : ", ": ", ": ") + words;
    }

    private List<String> skills(Track track) {
        Map<String, Integer> odds = new LinkedHashMap<>();
        switch (track) {
            case JAVA_BACKEND -> add(odds, "java", 100, "spring-boot", 85, "spring", 30, "postgresql", 45, "mysql", 30,
                    "oracle", 20, "sql", 60, "hibernate", 55, "rest", 70, "docker", 55, "git", 80, "maven", 50,
                    "junit", 40, "kafka", 20, "microservices", 35, "kubernetes", 15, "jenkins", 25);
            case FULLSTACK_JAVA -> add(odds, "java", 100, "spring-boot", 90, "angular", 55, "react", 45,
                    "javascript", 80, "typescript", 60, "sql", 60, "postgresql", 40, "mysql", 40, "rest", 70,
                    "docker", 40, "git", 80);
            case JAVA_EE -> add(odds, "java", 100, "javaee", 100, "spring", 45, "spring-boot", 25, "oracle", 70,
                    "sql", 80, "hibernate", 60, "maven", 60, "git", 40, "soap", 40);
            case KOTLIN -> add(odds, "kotlin", 100, "spring-boot", 80, "java", 40, "android", 25, "postgresql", 60,
                    "rest", 70, "docker", 50, "git", 80);
            case PHP -> add(odds, "php", 100, "laravel", 70, "symfony", 30, "mysql", 80, "javascript", 60, "git", 60,
                    "html", 70, "css", 60, "rest", 40, "docker", 25);
            case DOTNET -> add(odds, "csharp", 100, "dotnet", 90, "aspnet", 60, "sqlserver", 80, "sql", 60,
                    "angular", 30, "javascript", 50, "git", 70, "azure", 40, "rest", 50, "docker", 25);
            case PYTHON_DATA -> add(odds, "python", 100, "sql", 80, "pandas", 60, "powerbi", 40, "machinelearning", 45,
                    "django", 25, "spark", 25, "postgresql", 30, "git", 60, "docker", 30);
            case NODE -> add(odds, "javascript", 100, "node", 100, "express", 70, "typescript", 55, "mongodb", 70,
                    "react", 40, "rest", 70, "docker", 40, "git", 80);
            case FRONTEND -> add(odds, "javascript", 100, "react", 60, "angular", 30, "vue", 15, "typescript", 55,
                    "html", 90, "css", 90, "git", 70, "figma", 30);
            case MOBILE -> add(odds, "android", 55, "flutter", 45, "ios", 20, "kotlin", 30, "java", 30, "firebase", 55,
                    "rest", 50, "git", 70);
            case DEVOPS -> add(odds, "docker", 100, "kubernetes", 70, "linux", 90, "jenkins", 60, "cicd", 70,
                    "terraform", 35, "ansible", 45, "aws", 45, "azure", 25, "git", 80, "python", 30);
            case QA -> add(odds, "testing", 100, "selenium", 70, "cypress", 35, "playwright", 20, "jira", 70,
                    "java", 25, "sql", 40, "git", 50);
            case NON_IT -> add(odds, "excel", 90, "word", 60, "sage", 30, "accounting", 40, "marketing", 30,
                    "communication", 50, "sales", 30);
            case STUDENT -> add(odds, "java", 80, "spring-boot", 45, "python", 40, "javascript", 50, "react", 30,
                    "sql", 60, "mysql", 40, "git", 60, "docker", 20);
        }
        List<String> skills = new ArrayList<>(odds.entrySet().stream()
                .filter(e -> chance(e.getValue()))
                .map(Map.Entry::getKey)
                .toList());
        // Un développeur Java back-end connaît toujours Spring sous une forme ou une autre.
        if (track == Track.JAVA_BACKEND && !skills.contains("spring-boot") && !skills.contains("spring")) {
            skills.add("spring-boot");
        }
        return skills;
    }

    private static void add(Map<String, Integer> odds, Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) {
            odds.put((String) pairs[i], (Integer) pairs[i + 1]);
        }
    }

    private List<Position> positions(Track track, String language, boolean female, int months, List<String> skills) {
        List<Position> positions = new ArrayList<>();
        int count = months < 6 ? 0 : months < 36 ? 1 : months < 84 ? 2 : 3;
        YearMonth end = chance(70) ? null : now.minusMonths(1 + random.nextInt(3));
        int remaining = months;
        YearMonth cursor = end == null ? now : end;
        for (int i = 0; i < count; i++) {
            int length = i == count - 1 ? remaining : Math.max(8, remaining / (count - i) + random.nextInt(7) - 3);
            remaining -= length;
            YearMonth start = cursor.minusMonths(length - 1);
            positions.add(new Position(title(track, language, female), pick(COMPANIES), start,
                    i == 0 ? end : cursor, bullets(track, language, skills), false));
            cursor = start.minusMonths(1 + random.nextInt(2));
        }
        // Les stages précèdent le premier emploi (ou le présent, pour un étudiant).
        int internships = track == Track.STUDENT ? 1 + random.nextInt(2) : months < 48 && chance(70) ? 1 : 0;
        for (int i = 0; i < internships; i++) {
            YearMonth stop = cursor.minusMonths(1 + random.nextInt(6));
            YearMonth start = stop.minusMonths(1 + random.nextInt(5));
            positions.add(new Position(internshipTitle(track, language, female), pick(COMPANIES), start, stop,
                    bullets(track, language, skills), true));
            cursor = start;
        }
        return positions;
    }

    private List<Diploma> diplomas(Track track, String language, List<Position> positions) {
        int graduation = positions.stream()
                .filter(p -> !p.internship())
                .map(p -> p.start().getYear())
                .min(Integer::compare)
                .orElse(now.getYear() + (track == Track.STUDENT ? 1 : 0));
        String level = weighted("BAC5", 68, "BAC3", 20, "BAC2", 12);
        List<Diploma> diplomas = new ArrayList<>();
        String school = pick(SCHOOLS);
        boolean it = track != Track.NON_IT;
        String label = switch (level) {
            case "BAC5" -> switch (language) {
                case "en" -> it ? "Engineering degree in Computer Science" : "Master's degree in Management";
                case "ar" -> it ? "دبلوم مهندس دولة في الإعلاميات" : "ماستر في التدبير";
                default -> it ? pick("Diplôme d'ingénieur en informatique", "Cycle ingénieur en génie informatique",
                        "Master en génie logiciel") : "Master en management des entreprises";
            };
            case "BAC3" -> switch (language) {
                case "en" -> it ? "Bachelor's degree in Software Engineering" : "Bachelor's degree in Accounting";
                case "ar" -> it ? "الإجازة المهنية في تطوير البرمجيات" : "الإجازة في الاقتصاد";
                default -> it ? "Licence professionnelle en développement informatique"
                        : "Licence en sciences économiques et gestion";
            };
            default -> switch (language) {
                case "en" -> it ? "DUT in Computer Science" : "BTS in Accounting";
                case "ar" -> it ? "دبلوم تقني متخصص في التنمية المعلوماتية" : "دبلوم تقني في المحاسبة";
                default -> it ? pick("DUT Génie Informatique", "BTS Développement des systèmes d'information")
                        : "BTS Comptabilité et gestion";
            };
        };
        int length = level.equals("BAC5") ? 5 : level.equals("BAC3") ? 3 : 2;
        diplomas.add(new Diploma(label, school, graduation - length, graduation));
        if (chance(60)) {
            String bac = switch (language) {
                case "en" -> "Baccalaureate in Mathematical Sciences";
                case "ar" -> "البكالوريا في العلوم الرياضية";
                default -> "Baccalauréat sciences mathématiques";
            };
            diplomas.add(new Diploma(bac, "Lycée Ibn Sina", graduation - length - 1, graduation - length));
        }
        return diplomas;
    }

    private String title(Track track, String language, boolean female) {
        String dev = female ? "Développeuse" : "Développeur";
        String engineer = female ? "Ingénieure" : "Ingénieur";
        if (language.equals("en")) {
            return switch (track) {
                case JAVA_BACKEND -> pick("Java Developer", "Backend Engineer", "Software Engineer",
                        "Java Backend Developer");
                case FULLSTACK_JAVA -> pick("Full Stack Developer", "Software Engineer");
                case JAVA_EE -> pick("Java EE Developer", "Software Developer");
                case KOTLIN -> pick("Backend Developer", "Kotlin Developer");
                case PHP -> pick("PHP Developer", "Web Developer");
                case DOTNET -> pick(".NET Developer", "Software Engineer");
                case PYTHON_DATA -> pick("Data Analyst", "Data Scientist", "Python Developer");
                case NODE -> pick("Node.js Developer", "Backend Developer");
                case FRONTEND -> pick("Frontend Developer", "React Developer");
                case MOBILE -> pick("Mobile Developer", "Android Developer");
                case DEVOPS -> pick("DevOps Engineer", "Cloud Engineer");
                case QA -> pick("QA Engineer", "Test Engineer");
                case NON_IT -> pick("Accountant", "Marketing Manager", "Sales Representative", "HR Officer");
                case STUDENT -> "Computer Science Student";
            };
        }
        if (language.equals("ar")) {
            return switch (track) {
                case JAVA_BACKEND -> pick("مطور Java", "مهندس برمجيات", "مطور الواجهة الخلفية");
                case FULLSTACK_JAVA -> pick("مطور Full Stack", "مهندس برمجيات");
                case JAVA_EE, KOTLIN -> pick("مطور تطبيقات", "مهندس برمجيات");
                case PHP -> "مطور ويب";
                case DOTNET -> "مطور .NET";
                case PYTHON_DATA -> pick("محلل بيانات", "مطور Python");
                case NODE -> "مطور Node.js";
                case FRONTEND -> "مطور الواجهة الأمامية";
                case MOBILE -> "مطور تطبيقات الهاتف";
                case DEVOPS -> "مهندس DevOps";
                case QA -> "مهندس اختبار البرمجيات";
                case NON_IT -> pick("محاسب", "مسؤول التسويق", "مكلف بالموارد البشرية");
                case STUDENT -> "طالب مهندس في الإعلاميات";
            };
        }
        return switch (track) {
            case JAVA_BACKEND -> pick(dev + " Java", dev + " back-end", engineer + " logiciel",
                    dev + " Java Spring Boot");
            case FULLSTACK_JAVA -> pick(dev + " full stack", engineer + " d'études et développement");
            case JAVA_EE -> pick(dev + " JEE", engineer + " développement");
            case KOTLIN -> pick(dev + " back-end", engineer + " logiciel");
            case PHP -> pick(dev + " PHP", dev + " web");
            case DOTNET -> pick(dev + " .NET", engineer + " logiciel");
            case PYTHON_DATA -> pick("Data analyst", "Data scientist", dev + " Python");
            case NODE -> pick(dev + " Node.js", dev + " back-end");
            case FRONTEND -> pick(dev + " front-end", dev + " React");
            case MOBILE -> pick(dev + " mobile", dev + " Android");
            case DEVOPS -> pick(engineer + " DevOps", engineer + " cloud");
            case QA -> pick(engineer + " test", "Testeur logiciel");
            case NON_IT -> pick("Comptable", "Chargé de marketing", "Commercial", "Chargé RH");
            case STUDENT -> female ? "Élève ingénieure en informatique" : "Élève ingénieur en informatique";
        };
    }

    private String internshipTitle(Track track, String language, boolean female) {
        String base = switch (language) {
            case "en" -> "Intern";
            case "ar" -> "متدرب";
            default -> "Stagiaire";
        };
        boolean pfe = chance(40);
        return switch (language) {
            case "en" -> (pfe ? "Final year internship, " : "Internship, ") + title(track == Track.STUDENT
                    ? Track.JAVA_BACKEND : track, language, female);
            case "ar" -> (pfe ? "تدريب مشروع نهاية الدراسة " : "تدريب ") + title(track == Track.STUDENT
                    ? Track.JAVA_BACKEND : track, language, female);
            default -> (pfe ? "Stage PFE " : base + " ") + title(track == Track.STUDENT ? Track.JAVA_BACKEND : track,
                    language, female);
        };
    }

    /** Deux à quatre missions qui citent, au fil du texte, une partie des compétences pratiquées. */
    private List<String> bullets(Track track, String language, List<String> skills) {
        // La compétence principale d'abord, puis une autre au hasard.
        String a = skills.isEmpty() ? "" : spell(skills.getFirst());
        String b = skills.size() > 1 ? spell(skills.get(1 + random.nextInt(skills.size() - 1))) : a;
        String[][] sentences = switch (language) {
            case "en" -> new String[][] {
                {"Designed and delivered features with " + a + " and " + b},
                {"Built REST services used by the mobile and web clients"},
                {"Improved response times and fixed production incidents"},
                {"Wrote automated tests and took part in code reviews"},
                {"Worked in an agile team with two-week sprints"}};
            case "ar" -> new String[][] {
                {"تطوير وظائف جديدة باستعمال " + a + " و " + b},
                {"إنجاز خدمات ويب لفائدة تطبيقات الهاتف والويب"},
                {"تحسين الأداء ومعالجة الأعطاب"},
                {"كتابة الاختبارات ومراجعة الشيفرة"},
                {"العمل ضمن فريق وفق منهجية Agile"}};
            default -> new String[][] {
                {"Conception et développement de fonctionnalités avec " + a + " et " + b},
                {"Mise en place de services web consommés par les applications mobile et web"},
                {"Amélioration des temps de réponse et correction des anomalies en production"},
                {"Rédaction de tests automatisés et revues de code"},
                {"Travail en équipe agile, par sprints de deux semaines"}};
        };
        if (track == Track.NON_IT) {
            sentences = switch (language) {
                case "en" -> new String[][] {{"Prepared monthly reports and followed up client files"},
                    {"Coordinated with suppliers and internal teams"}};
                case "ar" -> new String[][] {{"إعداد التقارير الشهرية وتتبع ملفات الزبناء"},
                    {"التنسيق مع الموردين والمصالح الداخلية"}};
                default -> new String[][] {{"Préparation des rapports mensuels et suivi des dossiers clients"},
                    {"Coordination avec les fournisseurs et les services internes"}};
            };
        }
        List<String[]> pool = new ArrayList<>(Arrays.asList(sentences));
        String first = pool.removeFirst()[0];
        java.util.Collections.shuffle(pool, random);
        List<String> bullets = new ArrayList<>(List.of(first));
        pool.stream().limit(1 + random.nextInt(2)).forEach(s -> bullets.add(s[0]));
        return bullets;
    }

    /** Les différentes façons dont une même compétence s'écrit sur un CV. */
    String spell(String skill) {
        return switch (skill) {
            case "java" -> "Java";
            case "spring-boot" -> weighted("Spring Boot", 82, "SpringBoot", 8, "Spring boot", 10);
            case "spring" -> weighted("Spring", 60, "Spring Framework", 25, "Spring MVC", 15);
            case "javaee" -> pick("Java EE", "J2EE", "JEE");
            case "postgresql" -> weighted("PostgreSQL", 75, "Postgres", 15, "PostgreSql", 10);
            case "rest" -> pick("API REST", "REST APIs", "services web REST", "API RESTful");
            case "hibernate" -> pick("Hibernate", "JPA", "Hibernate/JPA");
            case "kotlin" -> "Kotlin";
            case "mysql" -> "MySQL";
            case "oracle" -> "Oracle";
            case "sql" -> "SQL";
            case "docker" -> "Docker";
            case "kubernetes" -> "Kubernetes";
            case "git" -> pick("Git", "Git", "GitLab", "GitHub");
            case "maven" -> "Maven";
            case "junit" -> pick("JUnit", "JUnit 5");
            case "kafka" -> pick("Kafka", "Apache Kafka");
            case "microservices" -> pick("Microservices", "microservices");
            case "jenkins" -> "Jenkins";
            case "angular" -> "Angular";
            case "react" -> pick("React", "React.js", "ReactJS");
            case "vue" -> "Vue.js";
            case "javascript" -> "JavaScript";
            case "typescript" -> "TypeScript";
            case "soap" -> "SOAP";
            case "android" -> "Android";
            case "php" -> "PHP";
            case "laravel" -> "Laravel";
            case "symfony" -> "Symfony";
            case "html" -> "HTML";
            case "css" -> "CSS";
            case "csharp" -> "C#";
            case "dotnet" -> pick(".NET", ".NET Core");
            case "aspnet" -> "ASP.NET";
            case "sqlserver" -> "SQL Server";
            case "azure" -> "Azure";
            case "python" -> "Python";
            case "pandas" -> "Pandas";
            case "powerbi" -> "Power BI";
            case "machinelearning" -> "Machine Learning";
            case "django" -> "Django";
            case "spark" -> "Spark";
            case "node" -> pick("Node.js", "NodeJS");
            case "express" -> "Express";
            case "mongodb" -> "MongoDB";
            case "figma" -> "Figma";
            case "flutter" -> "Flutter";
            case "ios" -> "iOS";
            case "firebase" -> "Firebase";
            case "linux" -> "Linux";
            case "cicd" -> "CI/CD";
            case "terraform" -> "Terraform";
            case "ansible" -> "Ansible";
            case "aws" -> "AWS";
            case "testing" -> pick("Tests logiciels", "Recette fonctionnelle");
            case "selenium" -> "Selenium";
            case "cypress" -> "Cypress";
            case "playwright" -> "Playwright";
            case "jira" -> "Jira";
            case "excel" -> "Excel";
            case "word" -> "Word";
            case "sage" -> "Sage";
            case "accounting" -> "Comptabilité";
            case "marketing" -> "Marketing digital";
            case "communication" -> "Communication";
            case "sales" -> "Vente";
            default -> throw new IllegalArgumentException(skill);
        };
    }

    private boolean chance(int percent) {
        return random.nextInt(100) < percent;
    }

    private <T> T pick(T[] values) {
        return values[random.nextInt(values.length)];
    }

    private String pick(String... values) {
        return values[random.nextInt(values.length)];
    }

    /** Tirage dans des paires « valeur, poids ». */
    private String weighted(Object... pairs) {
        int total = 0;
        for (int i = 1; i < pairs.length; i += 2) {
            total += (Integer) pairs[i];
        }
        int roll = random.nextInt(total);
        for (int i = 0; i < pairs.length; i += 2) {
            roll -= (Integer) pairs[i + 1];
            if (roll < 0) {
                return (String) pairs[i];
            }
        }
        throw new IllegalStateException();
    }
}

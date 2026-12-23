package ma.talenthub.charge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;

/**
 * Des candidats fictifs, variés et reproductibles : la personne numéro {@code i} est toujours la même,
 * en base comme dans l'index de recherche.
 */
final class Profils {

    record Person(String firstName, String lastName, String email, String phone, String city, String headline,
            List<String> skills, List<String> languages, String education, int experienceMonths,
            String availability, List<String> tags, String text, String letter, int score) {
    }

    private record Job(String title, List<String> skills) {
    }

    private static final String[] FIRST = {"Salma", "Youssef", "Fatima", "Mohamed", "Khadija", "Ahmed", "Imane",
            "Omar", "Sara", "Mehdi", "Nadia", "Hamza", "Aya", "Anas", "Hajar", "Karim", "Meryem", "Soufiane",
            "Zineb", "Yassine", "Amina", "Reda", "Loubna", "Ayoub", "Ghita", "Ismail", "Rania", "Othmane",
            "Chaimae", "Bilal", "Houda", "Tarik", "Sanae", "Walid", "Asmaa", "Nabil", "Kaoutar", "Adil",
            "Ikram", "Marouane", "Leïla", "Hicham", "Oumaima", "Rachid", "Siham", "Driss", "Btissam", "Taha"};
    private static final String[] LAST = {"Alaoui", "Bennani", "El Amrani", "Tazi", "Berrada", "Chraibi",
            "Lahlou", "El Fassi", "Idrissi", "Benjelloun", "Ouazzani", "Skalli", "Naciri", "Kettani", "Filali",
            "Sebti", "Bensouda", "Cherkaoui", "El Khattabi", "Amrani", "Bouzid", "Ait Benhaddou", "Ziani",
            "Haddad", "Mansouri", "El Alami", "Rifai", "Saidi", "Belkadi", "Ouahbi", "Lamrani", "Sqalli",
            "Tahiri", "El Mouden", "Zerouali", "Kabbaj", "Daoudi", "Hajji", "Mekouar", "Bennis"};
    /** Villes par poids : les deux premières concentrent la moitié des profils. */
    private static final String[] CITIES = {"Casablanca", "Rabat", "Marrakech", "Tanger", "Fès", "Agadir",
            "Safi", "Meknès", "Oujda", "Kénitra", "El Jadida", "Tétouan", "Béni Mellal", "Mohammedia", "Salé"};
    private static final int[] CITY_WEIGHTS = {35, 15, 8, 8, 6, 5, 3, 3, 3, 3, 2, 2, 2, 2, 3};
    private static final Job[] JOBS = {
            job("Développeur Java", "Java", "Spring Boot", "Spring", "Hibernate", "PostgreSQL", "Maven",
                    "API REST", "JUnit", "Docker", "Kafka", "Microservices", "Git"),
            job("Développeuse front-end", "JavaScript", "TypeScript", "React", "Angular", "Vue.js", "HTML",
                    "CSS", "Figma", "Node.js", "Git"),
            job("Data analyst", "SQL", "Python", "Power BI", "Excel", "Tableau", "Pandas", "Statistiques"),
            job("Data engineer", "Python", "Spark", "Airflow", "SQL", "Kafka", "AWS", "Docker"),
            job("Ingénieur DevOps", "Linux", "Docker", "Kubernetes", "Ansible", "Terraform", "AWS", "Azure",
                    "CI/CD", "Jenkins", "Prometheus"),
            job("Développeur .NET", "C#", ".NET", "SQL Server", "Azure", "API REST", "Git"),
            job("Développeur PHP", "PHP", "Laravel", "Symfony", "MySQL", "JavaScript", "Git"),
            job("Développeur mobile", "Kotlin", "Swift", "Flutter", "Android", "iOS", "API REST"),
            job("Comptable", "Comptabilité", "Sage", "Fiscalité", "Excel", "Paie", "Rapprochement bancaire"),
            job("Contrôleur de gestion", "Contrôle de gestion", "Excel", "Power BI", "SAP", "Budget"),
            job("Chargé de recrutement", "Recrutement", "Sourcing", "Entretiens", "Paie", "Droit du travail"),
            job("Commercial B2B", "Vente", "Négociation", "CRM", "Prospection", "Marketing digital"),
            job("Responsable marketing", "Marketing digital", "SEO", "Google Ads", "Réseaux sociaux", "Excel"),
            job("Chef de projet", "Gestion de projet", "Scrum", "Jira", "Communication", "Budget"),
            job("Ingénieur qualité", "ISO 9001", "Lean", "Six Sigma", "Audit", "Excel"),
            job("Technicien réseau", "Réseaux", "Cisco", "Windows Server", "Linux", "Sécurité")};
    private static final String[] COMPANY_HEADS = {"Atlas", "Digital", "Soft", "Tech", "Nord", "Sud", "Medina",
            "Océan", "Argan", "Cèdre", "Zénith", "Nova", "Sigma", "Delta", "Maghreb", "Horizon"};
    private static final String[] COMPANY_TAILS = {"Solutions", "Services", "Conseil", "Systems", "Group",
            "Industries", "Labs", "Consulting", "Network", "Data", "Distribution", "Finance"};
    private static final String[] SCHOOLS = {"ENSA Safi", "ENSA Marrakech", "EMI Rabat", "INPT Rabat",
            "ENSIAS Rabat", "ENCG Settat", "FST Mohammedia", "EST Casablanca", "ISCAE Casablanca",
            "Faculté des sciences de Fès", "OFPPT", "UIR", "Université Hassan II"};
    private static final String[] VERBS = {"Conception", "Développement", "Mise en place", "Refonte",
            "Maintenance", "Automatisation", "Suivi", "Pilotage", "Optimisation", "Migration", "Analyse",
            "Déploiement", "Documentation", "Audit"};
    private static final String[] OBJECTS = {"d'une plateforme de paiement", "du système de facturation",
            "des tableaux de bord", "d'une application mobile", "des processus de clôture", "du portail client",
            "de la chaîne d'intégration", "des campagnes d'acquisition", "du référentiel produits",
            "d'un entrepôt de données", "des recrutements de l'équipe", "du réseau des agences",
            "d'un outil de gestion des stocks", "de la relation fournisseurs"};
    private static final String[] RESULTS = {"avec des délais réduits de moitié", "pour 40 agences",
            "en équipe de six personnes", "en méthode agile", "avec des tests automatisés",
            "et formation des utilisateurs", "avec un suivi hebdomadaire des indicateurs",
            "en lien direct avec la direction", "sur un périmètre international"};
    private static final String[] TAGS = {"à relancer", "bilingue", "senior", "alternance", "recommandé",
            "salon emploi", "disponible vite"};
    private static final String[] SYLLABLES = {"ka", "ri", "mo", "za", "ne", "lu", "ti", "sa", "bo", "de",
            "fa", "gi", "ha", "jo", "ku", "la", "mi", "nu", "po", "ra", "se", "tu", "va", "wi", "yo", "zu",
            "al", "en", "or", "ux", "ia", "el"};

    private Profils() {
    }

    private static Job job(String title, String... skills) {
        return new Job(title, List.of(skills));
    }

    static Person person(long i) {
        SplittableRandom random = new SplittableRandom(0x5eed_1234L ^ (i * 0x9E3779B97F4A7C15L));
        String first = pick(random, FIRST);
        String last = pick(random, LAST);
        Job job = JOBS[random.nextInt(JOBS.length)];
        String city = city(random);
        int months = (int) (Math.pow(random.nextDouble(), 1.8) * 240);
        String education = education(random.nextInt(100));
        List<String> skills = skills(random, job);
        List<String> languages = new ArrayList<>();
        if (random.nextInt(10) < 9) {
            languages.add("fr");
        }
        if (random.nextInt(10) < 8) {
            languages.add("ar");
        }
        if (random.nextInt(100) < 65) {
            languages.add("en");
        }
        if (random.nextInt(10) == 0) {
            languages.add("es");
        }
        String headline = job.title() + (months > 96 ? " senior" : months < 24 ? " junior" : "");
        String email = slug(first) + "." + slug(last) + "." + i + "@charge.example.com";
        String phone = "+212 6" + (10_000_000 + random.nextInt(90_000_000));
        List<String> tags = random.nextInt(10) == 0 ? List.of(pick(random, TAGS)) : List.of();
        int language = random.nextInt(100);
        String text = language < 8 ? arabic(random, first, last, job, skills, city, months)
                : language < 20 ? english(random, first, last, job, skills, city, months)
                : french(random, first, last, headline, skills, city, months, email, phone, education);
        String letter = random.nextInt(4) == 0 ? letter(random, job, skills, city) : null;
        String availability = availability(random.nextInt(100));
        return new Person(first, last, email, phone, city, headline, skills, languages, education, months,
                availability, tags, text, letter, 20 + random.nextInt(76));
    }

    private static String french(SplittableRandom random, String first, String last, String headline,
            List<String> skills, String city, int months, String email, String phone, String education) {
        StringBuilder cv = new StringBuilder();
        cv.append(first).append(' ').append(last).append('\n').append(headline).append(", ")
                .append(months / 12).append(" ans d'expérience\n").append(city).append(" · ").append(email)
                .append(" · ").append(phone).append("\n\nProfil : ").append(pick(random, VERBS)).append(' ')
                .append(pick(random, OBJECTS)).append(' ').append(pick(random, RESULTS))
                .append(". Rigoureux et curieux, à l'aise avec ").append(skills.getFirst()).append(".\n\n")
                .append("Expériences\n");
        int jobs = 1 + random.nextInt(3);
        for (int j = 0; j < jobs; j++) {
            int year = 2025 - j * (1 + random.nextInt(3));
            cv.append("- ").append(headline).append(" chez ").append(company(random)).append(" (")
                    .append(year - 1 - random.nextInt(3)).append(" - ").append(year).append(") : ");
            for (int s = 0; s < 2 + random.nextInt(2); s++) {
                cv.append(pick(random, VERBS)).append(' ').append(pick(random, OBJECTS)).append(" avec ")
                        .append(skills.get(random.nextInt(skills.size()))).append(' ')
                        .append(pick(random, RESULTS)).append(". ");
            }
            cv.append("Projet ").append(word(random)).append(" pour le client ").append(word(random)).append(".\n");
        }
        cv.append("\nCompétences : ").append(String.join(", ", skills)).append("\nFormation : ")
                .append(diploma(education)).append(" — ").append(pick(random, SCHOOLS)).append(", ")
                .append(2025 - months / 12).append("\nRéférences : ").append(word(random)).append(' ')
                .append(word(random)).append('\n');
        return cv.toString();
    }

    private static String english(SplittableRandom random, String first, String last, Job job,
            List<String> skills, String city, int months) {
        return first + " " + last + "\n" + job.title() + " — " + months / 12 + " years of experience\n" + city
                + "\n\nWorked at " + company(random) + " and " + company(random) + ". Designed and delivered "
                + "internal products with " + String.join(", ", skills) + ". Improved reporting and reduced "
                + "processing time for the " + word(random) + " programme.\n\nEducation: engineering degree, "
                + pick(random, SCHOOLS) + "\nReferences: " + word(random) + " " + word(random) + "\n";
    }

    private static String arabic(SplittableRandom random, String first, String last, Job job,
            List<String> skills, String city, int months) {
        return first + " " + last + "\n" + job.title() + "\nالمدينة : " + city + "\nخبرة " + months / 12
                + " سنوات في تطوير وتدبير المشاريع داخل شركة " + company(random)
                + ".\nالمهارات : " + String.join("، ", skills)
                + "\nالتكوين : مهندس دولة من " + pick(random, SCHOOLS) + "\nمرجع " + word(random) + "\n";
    }

    private static String letter(SplittableRandom random, Job job, List<String> skills, String city) {
        return "Madame, Monsieur,\nActuellement " + job.title().toLowerCase() + " à " + city + ", je souhaite "
                + "rejoindre votre équipe. Mon expérience en " + skills.getFirst() + " et en "
                + skills.getLast() + " me permettrait de contribuer rapidement. " + pick(random, VERBS) + " "
                + pick(random, OBJECTS) + " : un travail que j'ai mené " + pick(random, RESULTS) + ".\n"
                + "Cordialement " + word(random);
    }

    private static List<String> skills(SplittableRandom random, Job job) {
        Set<String> skills = new LinkedHashSet<>();
        int count = 3 + random.nextInt(Math.min(6, job.skills().size() - 2));
        while (skills.size() < count) {
            skills.add(job.skills().get(random.nextInt(job.skills().size())));
        }
        // Une compétence d'un autre métier, parfois : les profils réels ne sont pas purs.
        if (random.nextInt(5) == 0) {
            Job other = JOBS[random.nextInt(JOBS.length)];
            skills.add(other.skills().get(random.nextInt(other.skills().size())));
        }
        return List.copyOf(skills);
    }

    private static String city(SplittableRandom random) {
        int roll = random.nextInt(100);
        for (int i = 0; i < CITIES.length; i++) {
            roll -= CITY_WEIGHTS[i];
            if (roll < 0) {
                return CITIES[i];
            }
        }
        return CITIES[0];
    }

    private static String education(int roll) {
        return roll < 3 ? "NONE" : roll < 13 ? "BAC" : roll < 33 ? "BAC2" : roll < 53 ? "BAC3"
                : roll < 98 ? "BAC5" : "DOCTORATE";
    }

    private static String diploma(String education) {
        return switch (education) {
            case "NONE" -> "Autodidacte";
            case "BAC" -> "Baccalauréat";
            case "BAC2" -> "DUT / BTS";
            case "BAC3" -> "Licence professionnelle";
            case "BAC5" -> "Diplôme d'ingénieur ou master (Bac+5)";
            default -> "Doctorat";
        };
    }

    private static String availability(int roll) {
        return roll < 40 ? "IMMEDIATE" : roll < 70 ? "ONE_MONTH" : roll < 90 ? "THREE_MONTHS" : "LATER";
    }

    private static String company(SplittableRandom random) {
        return pick(random, COMPANY_HEADS) + " " + pick(random, COMPANY_TAILS);
    }

    /** Un mot inventé, tiré surtout parmi les plus courants : la longue traîne d'un vrai vocabulaire. */
    private static String word(SplittableRandom random) {
        int rank = (int) (Math.pow(random.nextDouble(), 3) * 50_000);
        StringBuilder word = new StringBuilder();
        for (int n = rank + SYLLABLES.length; n > 0; n /= SYLLABLES.length) {
            word.append(SYLLABLES[n % SYLLABLES.length]);
        }
        return word.toString();
    }

    private static String pick(SplittableRandom random, String[] values) {
        return values[random.nextInt(values.length)];
    }

    private static String slug(String name) {
        return java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").replaceAll("[^A-Za-z]", "").toLowerCase();
    }
}

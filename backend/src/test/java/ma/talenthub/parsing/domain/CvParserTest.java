package ma.talenthub.parsing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import ma.talenthub.offers.EducationLevel;
import ma.talenthub.offers.LanguageLevel;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.ReferentialFixture;
import org.junit.jupiter.api.Test;

class CvParserTest {

    private static final YearMonth NOW = YearMonth.of(2026, 12);

    private final CvParser parser = new CvParser(ReferentialFixture.load());

    private CvProfile parse(String text) {
        return parser.parse(TextExtractor.clean(text), NOW);
    }

    @Test
    void readsAFrenchCv() {
        CvProfile profile = parse("""
                Salma BENNANI
                Développeuse Java
                salma.bennani@example.com | +212 6 61 23 45 67
                Quartier Maârif, Casablanca

                PROFIL
                Développeuse passionnée par les API.

                EXPÉRIENCES PROFESSIONNELLES
                Développeuse Java — Atos Maroc, Casablanca
                Janvier 2023 - Présent
                • Microservices Spring Boot, Kafka, PostgreSQL

                Développeuse back-end | Sqli
                06/2021 - 12/2022

                Stage PFE chez HPS (mars 2021 – mai 2021)

                FORMATION
                Diplôme d'ingénieur d'état en informatique, ENSA Safi (2018 - 2021)
                Baccalauréat sciences mathématiques, 2016

                COMPÉTENCES
                Langages : Java, TypeScript, SQL
                Frameworks : Spring Boot, Angular
                Outils : Git, Docker, k8s

                LANGUES
                Arabe : langue maternelle
                Français : courant
                Anglais : B2
                """);

        assertThat(profile.firstName()).isEqualTo("Salma");
        assertThat(profile.lastName()).isEqualTo("Bennani");
        assertThat(profile.email()).isEqualTo("salma.bennani@example.com");
        assertThat(profile.phone()).isEqualTo("+212 6 61 23 45 67");
        assertThat(profile.city()).isEqualTo("Casablanca");
        assertThat(profile.headline()).isEqualTo("Développeuse Java");
        assertThat(profile.educationLevel()).isEqualTo(EducationLevel.BAC5);
        // De juin 2021 à décembre 2026, sans le stage.
        assertThat(profile.experienceMonths()).isEqualTo(67);
        assertThat(profile.internshipMonths()).isEqualTo(3);
        assertThat(profile.experiences()).hasSize(3);
        assertThat(profile.experiences().getFirst().title()).isEqualTo("Développeuse Java");
        assertThat(profile.experiences().getFirst().organization()).isEqualTo("Atos Maroc");
        assertThat(profile.experiences().getFirst().end()).isNull();
        assertThat(profile.experiences().get(1).organization()).isEqualTo("Sqli");
        assertThat(profile.experiences().get(2).internship()).isTrue();
        assertThat(profile.skills()).extracting(CvProfile.SkillMention::name)
                .contains("Java", "TypeScript", "SQL", "Spring Boot", "Angular", "Git", "Docker", "Kubernetes",
                        "Kafka", "PostgreSQL");
        assertThat(profile.languages()).containsExactly(
                new CvProfile.LanguageSkill("ar", LanguageLevel.NATIVE),
                new CvProfile.LanguageSkill("fr", LanguageLevel.C1),
                new CvProfile.LanguageSkill("en", LanguageLevel.B2));
    }

    @Test
    void readsAnEnglishCvWithoutLanguageSection() {
        CvProfile profile = parse("""
                John Smith
                Data Analyst
                john.smith@mail.test
                Rabat, Morocco

                Summary
                Data analyst with 4 years of experience in retail. Fluent English, basic French.

                Work Experience
                Data Analyst, Marjane
                Sep 2022 – present

                Junior Analyst, Orange
                2020-2022

                Education
                Master in Data Science, INPT Rabat, 2018 - 2020

                Technical Skills
                Python, R, SQL, Power BI, Tableau, Excel
                """);

        assertThat(profile.firstName()).isEqualTo("John");
        assertThat(profile.headline()).isEqualTo("Data Analyst");
        assertThat(profile.city()).isEqualTo("Rabat");
        assertThat(profile.educationLevel()).isEqualTo(EducationLevel.BAC5);
        // « 2020-2022 » compte deux ans, puis septembre 2022 à décembre 2026.
        assertThat(profile.experienceMonths()).isEqualTo(76);
        assertThat(profile.experiences()).extracting(CvProfile.Experience::title)
                .containsExactly("Data Analyst", "Junior Analyst");
        assertThat(profile.skills()).extracting(CvProfile.SkillMention::name)
                .contains("Python", "R", "SQL", "Power BI", "Tableau", "Excel");
        assertThat(profile.languages()).containsExactly(
                new CvProfile.LanguageSkill("en", LanguageLevel.C1),
                new CvProfile.LanguageSkill("fr", LanguageLevel.A2));
    }

    @Test
    void readsAnArabicCv() {
        CvProfile profile = parse("""
                يوسف العلمي
                youssef.alami@example.ma
                0661-998877
                مراكش

                الخبرة المهنية
                محاسب في شركة النور
                يناير 2021 - ديسمبر 2023

                التعليم
                الإجازة في المحاسبة، جامعة القاضي عياض 2020

                المهارات
                Excel، Sage

                اللغات
                العربية: اللغة الأم
                الفرنسية: جيد
                """);

        assertThat(profile.firstName()).isEqualTo("يوسف");
        assertThat(profile.lastName()).isEqualTo("العلمي");
        assertThat(profile.phone()).isEqualTo("0661-998877");
        assertThat(profile.city()).isEqualTo("Marrakech");
        assertThat(profile.experienceMonths()).isEqualTo(36);
        assertThat(profile.educationLevel()).isEqualTo(EducationLevel.BAC3);
        assertThat(profile.skills()).extracting(CvProfile.SkillMention::name).contains("Excel", "Sage");
        assertThat(profile.languages()).containsExactly(
                new CvProfile.LanguageSkill("ar", LanguageLevel.NATIVE),
                new CvProfile.LanguageSkill("fr", LanguageLevel.B1));
    }

    @Test
    void findsTheJobTitleWhenTheCompanyComesFirst() {
        CvProfile profile = parse("""
                Expérience professionnelle
                OCP Group — Ingénieur logiciel
                01/2022 - présent
                Stage chez HPS
                mars 2021 - mai 2021
                """);

        assertThat(profile.experiences().getFirst().title()).isEqualTo("Ingénieur logiciel");
        assertThat(profile.experiences().getFirst().organization()).isEqualTo("OCP Group");
    }

    @Test
    void tellsBeginnerSkillsFromPractisedOnes() {
        CvProfile profile = parse("""
                Compétences
                Java, Spring Boot, bases de données PostgreSQL, Visual Basic
                Notions : Python, Kafka
                Docker (débutant), initiation à Kubernetes
                معرفة أولية: Angular

                Expérience professionnelle
                Développeur, Capgemini
                01/2023 - présent
                Services Python en production
                """);

        assertThat(profile.skills()).filteredOn(CvProfile.SkillMention::basic)
                .extracting(CvProfile.SkillMention::name)
                .containsExactlyInAnyOrder("Kafka", "Docker", "Kubernetes", "Angular");
        // « Python » est aussi pratiqué : la mention en production l'emporte sur les notions.
        assertThat(profile.skills()).extracting(CvProfile.SkillMention::name)
                .contains("Java", "Spring Boot", "PostgreSQL", "Python");
    }

    /** Ordre de lecture d'un PDF à deux colonnes : la colonne de gauche d'abord. */
    @Test
    void readsATwoColumnCv() {
        CvProfile profile = parse("""
                Contact
                rachid.ouali@exemple.ma
                Rabat
                Compétences
                Java
                Langues
                Anglais : B1
                Rachid OUALI
                Ingénieur logiciel
                Parcours professionnel
                Ingénieur d'études, Capgemini
                01/2019 - 12/2023
                Applications Java EE puis microservices Spring
                Développeur, Freelance
                depuis janvier 2024
                """);

        assertThat(profile.lastName()).isEqualTo("Ouali");
        assertThat(profile.headline()).isEqualTo("Ingénieur logiciel");
        assertThat(profile.experiences()).extracting(CvProfile.Experience::title)
                .containsExactly("Ingénieur d'études", "Développeur");
        assertThat(profile.experiences()).extracting(CvProfile.Experience::organization)
                .containsExactly("Capgemini", "Freelance");
    }

    @Test
    void readsLevelsOnEitherSideOfTheLanguage() {
        CvProfile profile = parse("""
                Langues
                Bilingue français-arabe
                Anglais, niveau avancé
                Notions d'espagnol
                """);

        assertThat(profile.languages()).containsExactlyInAnyOrder(
                new CvProfile.LanguageSkill("fr", LanguageLevel.C2),
                new CvProfile.LanguageSkill("ar", LanguageLevel.C2),
                new CvProfile.LanguageSkill("en", LanguageLevel.C1),
                new CvProfile.LanguageSkill("es", LanguageLevel.A2));
    }

    @Test
    void anOngoingDiplomaCountsAsThePreviousLevel() {
        CvProfile profile = parse("""
                Ahmed TAZI
                Étudiant ingénieur

                Formation
                Cycle ingénieur en génie informatique, ENSA Safi 2025 - 2028
                Cycle préparatoire intégré 2023 - 2025

                Stages
                Stage d'été chez OCP, juillet - août 2025
                """);

        assertThat(profile.educationLevel()).isEqualTo(EducationLevel.BAC3);
        assertThat(profile.experienceMonths()).isZero();
        assertThat(profile.internshipMonths()).isEqualTo(2);
        assertThat(profile.experiences()).hasSize(1);
        assertThat(profile.experiences().getFirst().start()).isEqualTo("2025-07");
    }

    @Test
    void invents_nothingWhenTheTextSaysNothing() {
        CvProfile profile = parse("Bonjour, veuillez trouver mon parcours ci-joint. Cordialement.");

        assertThat(profile.experienceMonths()).isNull();
        assertThat(profile.educationLevel()).isNull();
        assertThat(profile.skills()).isEmpty();
        assertThat(profile.languages()).isEmpty();
        assertThat(profile.email()).isNull();
    }

    @Test
    void ambiguousNamesOnlyCountAmongSkills() {
        CvProfile profile = parse("""
                Sara IDRISSI

                Expérience
                Vendeuse chez Express, rue Oracle
                2022 - 2024

                Compétences
                Gestion de la relation client
                """);

        assertThat(profile.skills()).extracting(CvProfile.SkillMention::name)
                .doesNotContain("Express.js", "Oracle");
    }
}

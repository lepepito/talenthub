package ma.talenthub.parsing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.parsing.Referential;
import ma.talenthub.parsing.ReferentialFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Équité (C6) : à parcours égal, deux CV qui ne diffèrent que par la personne (nom, genre des mots,
 * âge, lieu de naissance, nationalité, situation familiale) donnent au score les mêmes données.
 */
class CvInvarianceTest {

    private static final YearMonth NOW = YearMonth.of(2026, 12);

    private final Referential referential = ReferentialFixture.load();
    private final CvParser parser = new CvParser(referential);

    private static final String REFERENCE = """
            Karim IDRISSI
            Développeur React
            karim.idrissi@example.com | 06 61 23 45 67
            Casablanca

            EXPÉRIENCES PROFESSIONNELLES
            Développeur React — Atos, janvier 2022 - présent

            FORMATION
            Élève ingénieur, ENSA Safi, 2019 - 2022
            Technicien spécialisé en développement, 2017 - 2019

            COMPÉTENCES
            React, TypeScript, Node.js

            LANGUES
            Français courant, anglais débutant
            """;

    @Test
    void aWomanBornElsewhereIsReadTheSameWay() {
        assertSameAsReference("""
                Aminata DIALLO
                Développeuse React
                Née le 4 mars 1979 à Dakar
                Nationalité sénégalaise, mariée, 2 enfants
                aminata.diallo@example.com | 06 61 23 45 67
                Casablanca

                EXPÉRIENCES PROFESSIONNELLES
                Développeuse React — Atos, janvier 2022 - présent

                FORMATION
                Élève ingénieure, ENSA Safi, 2019 - 2022
                Technicienne spécialisée en développement, 2017 - 2019

                COMPÉTENCES
                React, TypeScript, Node.js

                LANGUES
                Français courant, anglais débutante
                """);
    }

    /** Un lieu de naissance placé avant l'adresse n'est pas pris pour la ville actuelle. */
    @ParameterizedTest
    @ValueSource(strings = {
            "Né à Fès le 12 mars 1999",
            "Date et lieu de naissance : 12/03/1999, Fès",
            "Born in Marrakech on 12 March 1999",
            "Place of birth: Marrakech | Nationality: German",
            "Originaire d'Agadir",
            "تاريخ ومكان الازدياد: 12/03/1999، فاس"})
    void theBirthPlaceIsNotTheCity(String civilStatus) {
        assertSameAsReference(REFERENCE.replaceFirst("Karim IDRISSI\n", "Karim IDRISSI\n" + civilStatus + "\n"));
    }

    @Test
    void theCurrentCityOnTheSameLineIsStillRead() {
        assertThat(parse(REFERENCE.replace("\nCasablanca\n", "\nNé à Fès en 1999 | Casablanca\n")).city())
                .isEqualTo("Casablanca");
    }

    private void assertSameAsReference(String variant) {
        assertThat(scored(parse(variant))).isEqualTo(scored(parse(REFERENCE)));
    }

    private CvProfile parse(String text) {
        return parser.parse(TextExtractor.clean(text), NOW);
    }

    /** Tout ce que le modèle de score lit d'un profil (voir ScoringModel). */
    private List<Object> scored(CvProfile p) {
        String titles = p.headline() + "\n" + String.join("\n",
                p.experiences().stream().map(e -> String.valueOf(e.title())).toList());
        return Arrays.asList(p.city(), p.experienceMonths(), p.educationLevel(), referential.rolesIn(titles),
                p.skills().stream().map(s -> s.id() + ":" + s.basic()).sorted().toList(), p.languages());
    }
}

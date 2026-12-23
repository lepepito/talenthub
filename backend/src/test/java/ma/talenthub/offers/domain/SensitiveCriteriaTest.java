package ma.talenthub.offers.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import ma.talenthub.offers.domain.SensitiveCriteria.Category;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SensitiveCriteriaTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Sexe                                        | GENDER
            Homme                                       | GENDER
            Êtes-vous une femme ?                       | GENDER
            Poste réservé aux hommes uniquement         | GENDER
            Male candidates only                        | GENDER
            هل أنت رجل؟                                 | GENDER
            Quel âge avez-vous ?                        | AGE
            Date de naissance                           | AGE
            Avez-vous moins de 30 ans ?                 | AGE
            Êtes-vous âgé de plus de 45 ans ?           | AGE
            25 à 35 ans                                 | AGE
            What is your date of birth?                 | AGE
            كم عمرك؟                                    | AGE
            Situation familiale                         | FAMILY
            Êtes-vous marié(e) ?                        | FAMILY
            Avez-vous des enfants à charge ?            | FAMILY
            Comptez-vous avoir des enfants ?            | FAMILY
            Are you pregnant?                           | FAMILY
            هل أنت متزوج؟                               | FAMILY
            Quelle est votre religion ?                 | RELIGION
            Portez-vous le voile ?                      | RELIGION
            هل ترتدين الحجاب؟                           | RELIGION
            Nationalité marocaine                       | ORIGIN
            Quelle est votre nationalité ?              | ORIGIN
            What is your ethnicity?                     | ORIGIN
            ما هي جنسيتك؟                               | ORIGIN
            Avez-vous un handicap ?                     | HEALTH
            Do you have any health problems?            | HEALTH
            هل تعاني من مرض مزمن؟                       | HEALTH
            Êtes-vous membre d'un syndicat ?            | OPINIONS
            What are your political views?              | OPINIONS
            """)
    void criteriaAboutThePersonAreRefused(String text, Category category) {
        assertThat(SensitiveCriteria.find(text)).isEqualTo(Optional.of(category));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "Interfaces homme-machine",
        "Accompagnement des personnes en situation de handicap",
        "Soins aux personnes âgées de plus de 60 ans",
        "Éveil des enfants âgés de 3 à 6 ans",
        "Garde d'enfants",
        "Suivi de grossesse",
        "Race conditions",
        "Politique de sécurité",
        "Relations avec les syndicats",
        "Santé et sécurité au travail",
        "Gestion de l'état civil",
        "Évaluation de la situation familiale",
        "Enseignement de l'éducation islamique",
        "Sondages d'opinion politique",
        "Droit des femmes",
        "Java",
        "Avez-vous plus de 10 ans d'expérience ?",
        "Avez-vous plus de 30 ans d'expérience ?",
        "Avez-vous au moins 18 ans ?",
        "Avez-vous moins de 18 ans ?",
        "Avez-vous une autorisation de travail au Maroc ?",
        "Avez-vous besoin d'un aménagement pour l'entretien ?",
        "Quel genre de logiciels utilisez-vous ?",
        "Êtes-vous disponible le mois prochain ?",
        "هل لديك خبرة في التسويق؟",
        "Do you have experience with children's education software?",
    })
    void jobContentIsAllowed(String text) {
        assertThat(SensitiveCriteria.find(text)).isEmpty();
    }
}

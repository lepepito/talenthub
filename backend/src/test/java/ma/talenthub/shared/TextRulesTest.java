package ma.talenthub.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextRulesTest {

    @Test
    void slugsDropAccentsAndPunctuation() {
        assertThat(Slugs.slugify("Développeur Java / Spring (H-F)", "offre")).isEqualTo("developpeur-java-spring-h-f");
        assertThat(Slugs.slugify("مهندس", "offre")).isEqualTo("offre");
        assertThat(Slugs.slugify("a".repeat(80), "offre")).hasSize(60);
    }

    @Test
    void emailsAreComparedWithoutCaseOrSpaces() {
        assertThat(Emails.normalize("  Amine.Test@Exemple.MA ")).isEqualTo("amine.test@exemple.ma");
    }
}

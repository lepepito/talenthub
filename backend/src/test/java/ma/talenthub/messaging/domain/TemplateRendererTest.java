package ma.talenthub.messaging.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateRendererTest {

    @Test
    void variablesAreFilledIncludingGroupedOnes() {
        String text = TemplateRenderer.render(
                "Bonjour {{candidate.firstName}} {{candidate.lastName}}, {{offer.title}} : {{trackingUrl}}",
                Map.of("candidate.firstName", "Salma", "candidate.lastName", "Bennani", "offer.title", "Java <senior>",
                        "trackingUrl", "http://x/y"));

        assertThat(text).isEqualTo("Bonjour Salma Bennani, Java <senior> : http://x/y");
    }

    @Test
    void unknownVariablesAndPartialsAreReported() {
        assertThat(TemplateRenderer.unknownVariables("{{candidate.firstName}} {{candidate.password}} {{> secret}}"))
                .containsExactly("candidate.password", "> secret");
    }

    @Test
    void javaObjectsCannotBeInspected() {
        assertThat(TemplateRenderer.render("[{{candidate.firstName.class}}][{{candidate.class}}]",
                Map.of("candidate.firstName", "Salma"))).isEqualTo("[][]");
    }
}

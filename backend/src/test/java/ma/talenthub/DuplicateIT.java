package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Recette : un doublon arrivé par deux canaux est détecté puis fusionné sans perte d'historique. */
class DuplicateIT extends IntegrationTest {

    @Test
    void aCandidateArrivingByTwoChannelsIsDetectedThenMergedWithoutLosingHistory() throws Exception {
        Tenant company = registerCompany("Doublons");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String offerApplications = "/api/v1/offers/" + offer.path("id").asString() + "/applications";

        // Deux adresses différentes, le même téléphone écrit de deux façons.
        applyAs(company, offer, "Salma", "salma@exemple.ma", "06 12 34 56 78", "Rabat");
        applyAs(company, offer, "Salma", "salma.bennani@travail.ma", "+212612345678", "Fès");

        JsonNode board = send(company, get(offerApplications), null, 200);
        List<JsonNode> cards = board.path("applications").values().stream().toList();
        assertThat(cards).hasSize(2).allSatisfy(c -> assertThat(c.path("possibleDuplicate").asBoolean()).isTrue());

        JsonNode second = cards.stream().filter(c -> c.path("email").asString().endsWith("travail.ma")).findFirst()
                .orElseThrow();
        JsonNode first = cards.stream().filter(c -> c.path("email").asString().equals("salma@exemple.ma")).findFirst()
                .orElseThrow();
        String firstPath = "/api/v1/applications/" + first.path("id").asString();
        String secondPath = "/api/v1/applications/" + second.path("id").asString();
        String firstLink = trackingToken(send(company, get(firstPath), null, 200));
        send(company, post("/api/v1/applications/move"), """
                {"ids":["%s"],"stageId":"%s"}""".formatted(second.path("id").asString(),
                board.path("stages").path(1).path("id").asString()), 200);

        String duplicates = firstPath + "/duplicates";
        JsonNode found = send(company, get(duplicates), null, 200);
        assertThat(found.path(0).path("reasons").values().stream().map(JsonNode::asString))
                .containsExactly("SAME_PHONE");
        assertThat(found.path(0).path("candidate").path("email").asString()).isEqualTo("salma.bennani@travail.ma");

        JsonNode merged = send(company, post(duplicates + "/" + second.path("candidateId").asString() + "/merge"),
                null, 200);

        // Une seule candidature reste au tableau : la plus avancée.
        assertThat(merged.path("applicationId").asString()).isEqualTo(second.path("id").asString());
        JsonNode after = send(company, get(offerApplications), null, 200).path("applications");
        assertThat(after.size()).isEqualTo(1);
        assertThat(after.path(0).path("possibleDuplicate").asBoolean()).isFalse();

        JsonNode detail = send(company, get(secondPath), null, 200);
        assertThat(detail.path("candidate").path("email").asString()).isEqualTo("salma@exemple.ma");
        assertThat(detail.path("documents").size()).isEqualTo(2);
        assertThat(detail.path("consents").size()).isEqualTo(2);
        assertThat(detail.path("events").findValuesAsString("type"))
                .contains("DUPLICATE_MERGED", "STAGE_CHANGED", "RECEIVED");
        assertThat(detail.path("mergedProfiles").path(0).path("email").asString())
                .isEqualTo("salma.bennani@travail.ma");
        assertThat(detail.path("otherApplications").path(0).path("status").asString()).isEqualTo("MERGED");

        JsonNode closed = send(company, get(firstPath), null, 200);
        assertThat(closed.path("mergedInto").asString()).isEqualTo(second.path("id").asString());
        assertThat(closed.path("events").findValuesAsString("type")).contains("MERGED_INTO", "RECEIVED");
        send(company, post(firstPath + "/messages"), """
                {"subject":"Bonjour","body":"Texte"}""", 409);
        // Le lien déjà reçu par le candidat suit désormais la candidature gardée.
        assertThat(send(null, get("/api/v1/public/tracking/" + firstLink), null, 200).path("status").asString())
                .isEqualTo("IN_REVIEW");

        // L'ancienne adresse mène au profil gardé : pas de nouvelle candidature à la même offre.
        applyAs(company, offer, "Salma", "salma.bennani@travail.ma", "", "Fès");
        assertThat(send(company, get(offerApplications), null, 200).path("applications").size()).isEqualTo(1);
    }

    @Test
    void peopleConfirmedDifferentAreNotProposedAgain() throws Exception {
        Tenant company = registerCompany("Homonymes");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        applyAs(company, offer, "Youssef", "youssef1@exemple.ma", "06 00 00 00 01", "Rabat");
        applyAs(company, offer, "Youssef", "youssef2@exemple.ma", "06 00 00 00 02", "Rabat");
        String offerApplications = "/api/v1/offers/" + offer.path("id").asString() + "/applications";
        JsonNode card = send(company, get(offerApplications), null, 200).path("applications").path(0);
        String duplicates = "/api/v1/applications/" + card.path("id").asString() + "/duplicates";

        // Même nom et même ville : à vérifier.
        JsonNode found = send(company, get(duplicates), null, 200);
        assertThat(found.path(0).path("reasons").values().stream().map(JsonNode::asString))
                .containsExactly("SAME_NAME_AND_CITY");

        send(company, post(duplicates + "/" + found.path(0).path("candidate").path("id").asString() + "/dismiss"),
                null, 204);

        assertThat(send(company, get(duplicates), null, 200).size()).isZero();
        send(company, post(duplicates + "/" + UUID.randomUUID() + "/merge"), null, 409);
    }

    private static String trackingToken(JsonNode detail) {
        Matcher matcher = Pattern.compile("/suivi/([A-Za-z0-9._-]+)").matcher(detail.path("messages").toString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private void applyAs(Tenant company, JsonNode offer, String firstName, String email, String phone, String city)
            throws Exception {
        var form = form(offer, firstName, email, "yes");
        form.put("phone", phone);
        form.put("city", city);
        // Un fichier différent à chaque fois, pour que seul le critère testé rapproche les profils.
        byte[] cv = (new String(PDF, StandardCharsets.ISO_8859_1) + "\n%" + UUID.randomUUID())
                .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, cv).getStatus()).isEqualTo(202);
    }
}

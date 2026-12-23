package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Une fusion faite à tort s'annule : chacun retrouve sa fiche, sans perdre ce qui a été fait depuis. */
class MergeUndoIT extends IntegrationTest {

    @Test
    void anUndoneMergeRestoresBothPeopleAndKeepsLaterWork() throws Exception {
        Tenant company = registerCompany("Annulation");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Person hamza = applyAs(company, offer, "hamza@exemple.ma");
        Person other = applyAs(company, offer, "h.alaoui@exemple.ma");
        tag(company, hamza, "\"Senior\"");
        tag(company, other, "\"senior\",\"Java\"");
        note(company, other, "Appelé, disponible en mars");
        String stage = send(company, get(board(offer)), null, 200).path("stages").path(1).path("id").asString();
        send(company, post("/api/v1/applications/move"),
                "{\"ids\":[\"%s\"],\"stageId\":\"%s\"}".formatted(hamza.application(), stage), 200);

        merge(company, hamza, other);
        assertThat(send(company, get(board(offer)), null, 200).path("applications").size()).isEqualTo(1);
        // Après la fusion : une note, et l'étiquette venue de l'autre fiche est retirée.
        note(company, hamza, "Entretien à prévoir");
        tag(company, hamza, "\"Senior\"");

        JsonNode merges = send(company, get(merges(hamza)), null, 200);
        assertThat(merges.size()).isEqualTo(1);
        assertThat(merges.path(0).path("profileId").asString()).isEqualTo(other.candidate());
        assertThat(merges.path(0).path("mergedBy").asString()).isNotBlank();
        assertThat(merges.path(0).path("blocker").isNull()).isTrue();
        String mergeId = merges.path(0).path("id").asString();

        JsonNode undone = undo(company, hamza, mergeId, false, 200);
        assertThat(undone.path("restored").asInt()).isPositive();
        assertThat(undone.path("keptAsChanged").asInt()).isPositive();

        assertThat(send(company, get(board(offer)), null, 200).path("applications").size()).isEqualTo(2);
        JsonNode mine = detail(company, hamza);
        JsonNode theirs = detail(company, other);
        assertThat(theirs.path("status").asString()).isEqualTo("ACTIVE");
        assertThat(theirs.path("mergedInto").isNull()).isTrue();
        assertThat(theirs.path("candidate").path("id").asString()).isEqualTo(other.candidate());
        assertThat(theirs.path("candidate").path("email").asString()).isEqualTo("h.alaoui@exemple.ma");
        assertThat(theirs.path("events").findValuesAsString("type")).contains("MERGED_INTO", "MERGE_UNDONE");
        assertThat(mine.path("mergedProfiles")).isEmpty();
        assertThat(mine.path("otherApplications")).isEmpty();
        for (JsonNode person : new JsonNode[] {mine, theirs}) {
            assertThat(person.path("documents").size()).isEqualTo(1);
            assertThat(person.path("consents").size()).isEqualTo(1);
        }
        // Chacun sa note ; celle écrite après la fusion reste où elle a été écrite.
        assertThat(notes(company, hamza)).containsExactly("Entretien à prévoir");
        assertThat(notes(company, other)).containsExactly("Appelé, disponible en mars");
        assertThat(tags(company, hamza)).isEqualTo("[\"Senior\"]");
        // Les étiquettes ignorent la casse : la première écriture de l'entreprise est reprise.
        assertThat(tags(company, other)).isEqualTo("[\"Senior\"]");
        assertThat(send(company, get(merges(hamza)), null, 200)).isEmpty();
        assertThat(undo(company, hamza, mergeId, false, 409).path("code").asString())
                .isEqualTo("merge.already_undone");

        // Toujours proposés comme doublons ; refusionnés, puis séparés pour de bon.
        String duplicates = "/api/v1/applications/" + hamza.application() + "/duplicates";
        assertThat(send(company, get(duplicates), null, 200).size()).isEqualTo(1);
        merge(company, hamza, other);
        undo(company, hamza, send(company, get(merges(hamza)), null, 200).path(0).path("id").asString(), true, 200);
        assertThat(send(company, get(duplicates), null, 200)).isEmpty();
        assertThat(send(company, get(board(offer)), null, 200).path("applications").size()).isEqualTo(2);
        assertThat(journaled(company)).isZero();
    }

    @Test
    void mergesAreUndoneFromTheLatestAndErasureEmptiesTheirJournal() throws Exception {
        Tenant company = registerCompany("Trois fiches");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        Person first = applyAs(company, offer, "a@exemple.ma");
        Person second = applyAs(company, offer, "b@exemple.ma");
        Person third = applyAs(company, offer, "c@exemple.ma");
        Person kept = merge(company, first, second);
        merge(company, kept, third);

        JsonNode merges = send(company, get(merges(kept)), null, 200);
        assertThat(merges.size()).isEqualTo(2);
        assertThat(merges.path(0).path("blocker").isNull()).isTrue();
        assertThat(merges.path(1).path("blocker").asString()).isEqualTo("LATER_MERGE");
        assertThat(undo(company, kept, merges.path(1).path("id").asString(), false, 409).path("code").asString())
                .isEqualTo("merge.later_first");

        undo(company, kept, merges.path(0).path("id").asString(), false, 200);
        undo(company, kept, merges.path(1).path("id").asString(), false, 200);
        assertThat(send(company, get(board(offer)), null, 200).path("applications").size()).isEqualTo(3);

        kept = merge(company, first, second);
        assertThat(journaled(company)).isPositive();
        String mergeId = send(company, get(merges(kept)), null, 200).path(0).path("id").asString();
        send(company, delete("/api/v1/candidates/" + kept.candidate() + "/personal-data"), null, 204);
        // Les anciennes valeurs (adresses, téléphone) partent avec le reste.
        assertThat(journaled(company)).isZero();
        assertThat(undo(company, kept, mergeId, false, 409).path("code").asString())
                .isEqualTo("candidate.anonymized");
    }

    private record Person(String application, String candidate) {
    }

    /** Candidature déposée ; même téléphone pour tous, ce qui les signale comme doublons. */
    private Person applyAs(Tenant company, JsonNode offer, String email) throws Exception {
        var form = form(offer, "Hamza", email, "yes");
        form.put("phone", "06 11 22 33 44");
        byte[] cv = (new String(PDF, StandardCharsets.ISO_8859_1) + "\n%" + UUID.randomUUID())
                .getBytes(StandardCharsets.ISO_8859_1);
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, cv).getStatus()).isEqualTo(202);
        JsonNode card = send(company, get(board(offer)), null, 200).path("applications").values().stream()
                .filter(c -> c.path("email").asString().equals(email))
                .findFirst()
                .orElseThrow();
        return new Person(card.path("id").asString(), card.path("candidateId").asString());
    }

    /** @return la personne gardée, avec la candidature qui la représente désormais */
    private Person merge(Tenant company, Person kept, Person absorbed) throws Exception {
        String path = "/api/v1/applications/" + kept.application() + "/duplicates/" + absorbed.candidate() + "/merge";
        String shown = send(company, post(path), null, 200).path("applicationId").asString();
        return new Person(shown, kept.candidate());
    }

    private JsonNode undo(Tenant company, Person person, String mergeId, boolean differentPeople, int status)
            throws Exception {
        return send(company, post(merges(person) + "/" + mergeId + "/undo"),
                "{\"differentPeople\":" + differentPeople + "}", status);
    }

    private static String board(JsonNode offer) {
        return "/api/v1/offers/" + offer.path("id").asString() + "/applications";
    }

    private static String merges(Person person) {
        return "/api/v1/applications/" + person.application() + "/merges";
    }

    private JsonNode detail(Tenant company, Person person) throws Exception {
        return send(company, get("/api/v1/applications/" + person.application()), null, 200);
    }

    private void tag(Tenant company, Person person, String labels) throws Exception {
        send(company, put("/api/v1/candidates/" + person.candidate() + "/tags"), "{\"tags\":[" + labels + "]}", 200);
    }

    private String tags(Tenant company, Person person) throws Exception {
        return send(company, get("/api/v1/candidates/" + person.candidate() + "/talent"), null, 200).path("tags")
                .toString();
    }

    private void note(Tenant company, Person person, String body) throws Exception {
        var request = multipart("/api/v1/applications/" + person.application() + "/notes")
                .file(new MockMultipartFile("note", "", MediaType.APPLICATION_JSON_VALUE,
                        json.writeValueAsBytes(Map.of("body", body))));
        assertThat(mvc.perform(as(company, request)).andReturn().getResponse().getStatus()).isEqualTo(201);
    }

    private java.util.List<String> notes(Tenant company, Person person) throws Exception {
        return send(company, get("/api/v1/applications/" + person.application() + "/notes"), null, 200).path("notes")
                .values()
                .stream()
                .map(n -> n.path("body").asString())
                .toList();
    }

    /** Lignes du journal de l'entreprise, lues hors application (la RLS ne s'applique pas ici). */
    private static long journaled(Tenant company) throws Exception {
        try (Connection connection = POSTGRES.createConnection("");
                PreparedStatement statement = connection
                        .prepareStatement("select count(*) from row_change where tenant_id = ?")) {
            statement.setObject(1, company.companyId());
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return result.getLong(1);
            }
        }
    }
}

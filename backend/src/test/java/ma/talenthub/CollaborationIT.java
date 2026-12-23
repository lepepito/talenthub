package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.JsonNode;

/** Notes, mentions et pièces jointes sur une candidature (B7). */
class CollaborationIT extends IntegrationTest {

    private record Member(Tenant session, String id, String email) {
    }

    @Test
    void colleaguesAreMentionedOnlyIfTheyCanSeeTheApplication() throws Exception {
        Tenant company = registerCompany("Atlas Notes");
        JsonNode offer = publishedOffer(company, "Développeur Java");
        String offerId = offer.path("id").asString();
        Member recruiter = member(company, "RECRUITER", "Omar Recruteur");
        Member manager = member(company, "HIRING_MANAGER", "Lina Responsable");
        Member stranger = member(company, "HIRING_MANAGER", "Karim Ailleurs");
        send(company, put("/api/v1/offers/" + offerId), """
                {"title":"Développeur Java","description":"D","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI","managerId":"%s"}""".formatted(manager.id()), 200);
        String application = applicant(company, offer, "Salma", "salma.notes@exemple.ma");
        String notes = "/api/v1/applications/" + application + "/notes";

        assertThat(note(recruiter.session(), application, "Avis @{" + stranger.id() + "} ?", 400)
                .path("code").asString()).isEqualTo("note.mention_no_access");
        assertThat(note(recruiter.session(), application, "  ", 400).path("code").asString()).isEqualTo("note.empty");
        JsonNode written = note(recruiter.session(), application, "@{" + manager.id() + "} peux-tu regarder ?", 201,
                new MockMultipartFile("files", "grille.pdf", "application/pdf", PDF));
        assertThat(written.path("mentions").path(0).path("name").asString()).isEqualTo("Lina Responsable");
        assertThat(message(manager.email(), "Omar Recruteur vous a cité").path("Text").asString())
                .contains("/offres/" + offerId + "?candidature=" + application + "&onglet=notes");

        JsonNode list = send(recruiter.session(), get(notes), null, 200);
        assertThat(list.path("notes")).hasSize(1);
        // Tous ceux qui voient cette candidature, soi excepté.
        assertThat(list.path("mentionable")).extracting(c -> c.path("name").asString())
                .containsExactlyInAnyOrder("Admin Atlas Notes", "Lina Responsable");
        send(stranger.session(), get(notes), null, 404);

        JsonNode mention = send(manager.session(), get("/api/v1/mentions"), null, 200).path(0);
        assertThat(mention.path("unread").asBoolean()).isTrue();
        assertThat(mention.path("excerpt").asString()).isEqualTo("@Lina Responsable peux-tu regarder ?");
        send(manager.session(), post(notes + "/read"), null, 204);
        assertThat(send(manager.session(), get("/api/v1/mentions"), null, 200).path(0).path("unread").asBoolean())
                .isFalse();

        String attachment = written.path("attachments").path(0).path("id").asString();
        String url = send(manager.session(), get("/api/v1/notes/attachments/" + attachment + "/link"), null, 200)
                .path("url").asString();
        var file = mvc.perform(get(url)).andReturn().getResponse();
        assertThat(file.getStatus()).isEqualTo(200);
        assertThat(file.getContentAsByteArray()).isEqualTo(PDF);
        assertThat(send(company, get("/api/v1/applications/" + application), null, 200).path("events")
                .findValuesAsString("type")).contains("NOTE_ADDED");

        // Le support lit les notes, mais n'ouvre pas les pièces jointes.
        Tenant support = supportOf(company);
        send(support, get(notes), null, 200);
        assertThat(send(support, get("/api/v1/notes/attachments/" + attachment + "/link"), null, 403)
                .path("code").asString()).isEqualTo("support.restricted");

        String noteId = written.path("id").asString();
        assertThat(send(manager.session(), delete("/api/v1/notes/" + noteId), null, 403).path("code").asString())
                .isEqualTo("note.not_yours");
        send(company, delete("/api/v1/notes/" + noteId), null, 204);
        assertThat(mvc.perform(get(url)).andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(send(company, get(notes), null, 200).path("notes")).isEmpty();
    }

    @Test
    void notesArePartOfTheCandidatesDataAndDisappearWithIt() throws Exception {
        Tenant company = registerCompany("Notes Données");
        JsonNode offer = publishedOffer(company, "Designer");
        Member colleague = member(company, "RECRUITER", "Nadia Collègue");
        String application = applicant(company, offer, "Imane", "imane.notes@exemple.ma");
        String candidate = send(company, get("/api/v1/applications/" + application), null, 200)
                .path("candidate").path("id").asString();
        note(company, application, "Très bon entretien, voir avec @{" + colleague.id() + "}", 201,
                new MockMultipartFile("files", "compte-rendu.pdf", "application/pdf", PDF));

        var export = mvc.perform(as(company, get("/api/v1/candidates/" + candidate + "/export"))).andReturn()
                .getResponse();
        assertThat(export.getStatus()).isEqualTo(200);
        String data = entry(export.getContentAsByteArray(), "donnees.json");
        assertThat(data).contains("Très bon entretien, voir avec @collègue", "compte-rendu.pdf")
                .doesNotContain("Nadia Collègue", colleague.id());

        send(company, delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        assertThat(send(company, get("/api/v1/applications/" + application + "/notes"), null, 200).path("notes"))
                .isEmpty();
        assertThat(send(colleague.session(), get("/api/v1/mentions"), null, 200)).isEmpty();
    }

    private Member member(Tenant company, String role, String name) throws Exception {
        String email = "membre-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        String id = send(company, post("/api/v1/users"), """
                {"email":"%s","fullName":"%s","role":"%s","password":"motdepasse-123"}"""
                .formatted(email, name, role), 201).path("id").asString();
        String token = send(null, post("/api/v1/auth/login"),
                "{\"email\":\"%s\",\"password\":\"motdepasse-123\"}".formatted(email), 200)
                .path("accessToken").asString();
        return new Member(new Tenant(company.companyId(), company.slug(), UUID.fromString(id), email, token, null), id,
                email);
    }

    private Tenant supportOf(Tenant company) throws Exception {
        Tenant editor = platformAdmin();
        String token = send(editor, post("/api/v1/platform/companies/" + company.companyId() + "/support-session"),
                "{\"reason\":\"Ticket 7 : note introuvable\"}", 200).path("accessToken").asString();
        return new Tenant(company.companyId(), company.slug(), editor.adminId(), editor.email(), token, null);
    }

    private String applicant(Tenant company, JsonNode offer, String firstName, String email) throws Exception {
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, firstName, email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0).path("id").asString();
    }

    private JsonNode note(Tenant author, String application, String body, int status, MockMultipartFile... files)
            throws Exception {
        var request = multipart("/api/v1/applications/" + application + "/notes")
                .file(new MockMultipartFile("note", "", MediaType.APPLICATION_JSON_VALUE,
                        json.writeValueAsBytes(java.util.Map.of("body", body))));
        for (MockMultipartFile file : files) {
            request.file(file);
        }
        var response = mvc.perform(as(author, request)).andReturn().getResponse();
        String content = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(response.getStatus()).as("%s", content).isEqualTo(status);
        return read(content);
    }

    private static String entry(byte[] zip, String name) throws IOException {
        try (var stream = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = stream.getNextEntry(); e != null; e = stream.getNextEntry()) {
                if (e.getName().equals(name)) {
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("Absent de l'archive : " + name);
    }
}

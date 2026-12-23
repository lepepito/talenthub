package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
import ma.talenthub.support.IntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Décision collégiale, lettre d'offre et signature électronique (D6). */
class HiringIT extends IntegrationTest {

    private record Member(String id, String email, Tenant session) {
    }

    private record Applicant(String application, String email) {
    }

    @Test
    void opinionsStayHiddenUntilEachPersonHasGivenTheirs() throws Exception {
        Tenant company = registerCompany("Collegiale SARL");
        Member manager = member(company, "Karim Responsable", "HIRING_MANAGER");
        Member other = member(company, "Lina Ailleurs", "HIRING_MANAGER");
        Member recruiter = member(company, "Omar Recruteur", "RECRUITER");
        String offer = offer(company, "Comptable", manager.id());
        Applicant applicant = applicant(company, offer, "Salma");
        String base = "/api/v1/applications/" + applicant.application() + "/decision";

        assertThat(send(company, get(base), null, 204)).isNull();
        assertThat(send(company, post(base), participants(other.id()), 400).path("code").asString())
                .isEqualTo("decision.participant_no_access");
        String decision = send(company, post(base), """
                {"participantIds":["%s","%s"],"question":"On propose le poste ?"}"""
                .formatted(manager.id(), recruiter.id()), 201).path("id").asString();
        assertThat(send(company, post(base), participants(manager.id()), 409).path("code").asString())
                .isEqualTo("decision.already_open");
        assertThat(message(manager.email(), "Votre avis pour l'embauche").path("Text").asString())
                .contains("Salma", "Comptable", "onglet=decision");
        assertThat(send(manager.session(), get("/api/v1/decisions/pending"), null, 200))
                .extracting(p -> p.path("decisionId").asString()).containsExactly(decision);

        String vote = "/api/v1/decisions/" + decision + "/vote";
        send(recruiter.session(), put(vote), "{\"choice\":\"FAVOR\",\"comment\":\"Solide en comptabilité\"}", 200);
        send(company, put(vote), "{\"choice\":\"AGAINST\"}", 403);
        // Le responsable n'a pas encore répondu : il sait qui a voté, pas quoi.
        JsonNode beforeVoting = send(manager.session(), get(base), null, 200);
        assertThat(beforeVoting.path("othersHidden").asBoolean()).isTrue();
        assertThat(beforeVoting.toString()).doesNotContain("Solide", "FAVOR");
        assertThat(beforeVoting.path("votes")).extracting(v -> v.path("voted").asBoolean()).contains(true, false);
        // Qui ne vote pas (l'administrateur) suit les avis au fil de l'eau.
        assertThat(send(company, get(base), null, 200).toString()).contains("Solide en comptabilité");

        JsonNode voted = send(manager.session(), put(vote), "{\"choice\":\"RESERVED\"}", 200);
        assertThat(voted.toString()).contains("Solide en comptabilité");
        assertThat(voted.path("canConclude").asBoolean()).isTrue();
        assertThat(send(manager.session(), get("/api/v1/decisions/pending"), null, 200)).isEmpty();

        String conclude = "/api/v1/decisions/" + decision + "/conclude";
        JsonNode done = send(manager.session(), post(conclude),
                "{\"outcome\":\"HIRE\",\"conclusion\":\"On propose.\"}", 200);
        assertThat(done.path("status").asString()).isEqualTo("DECIDED");
        assertThat(done.path("decidedByName").asString()).isEqualTo("Karim Responsable");
        assertThat(send(recruiter.session(), put(vote), "{\"choice\":\"FAVOR\"}", 409).path("code").asString())
                .isEqualTo("decision.closed");
        assertThat(send(company, get("/api/v1/applications/" + applicant.application()), null, 200)
                .path("events")).extracting(e -> e.path("type").asString())
                .contains("DECISION_OPENED", "DECISION_CONCLUDED");
    }

    @Test
    void theCandidateSignsTheLetterWithACodeSentToTheirAddress() throws Exception {
        Tenant company = registerCompany("Signature SARL");
        String offer = offer(company, "Développeuse Java", null);
        Applicant applicant = applicant(company, offer, "Salma");
        String letters = "/api/v1/applications/" + applicant.application() + "/letters";

        String text = send(company, post(letters + "/preview"), """
                {"locale":"fr","startDate":"%s","salary":12000,"currency":"MAD","period":"MONTH",
                 "trialPeriod":"3 mois","respondBy":"%s","signatoryName":"Yasmine Alaoui",
                 "signatoryRole":"Directrice"}"""
                .formatted(LocalDate.now().plusDays(45), LocalDate.now().plusDays(10)), 200)
                .path("content").asString();
        assertThat(text).contains("Salma Bennani", "**Développeuse Java**", "MAD par mois",
                "contrat à durée indéterminée (CDI)", "Période d'essai : 3 mois", "Yasmine Alaoui")
                .doesNotContain("{{", "Lieu de travail");

        String letter = send(company, post(letters), letterBody("fr", text), 201).path("id").asString();
        assertThat(text(pdf(company, letter))).contains("BROUILLON", "Salma Bennani", "Yasmine Alaoui");
        assertThat(send(company, post(letters), letterBody("fr", text), 409).path("code").asString())
                .isEqualTo("letter.in_progress");
        assertThat(send(company, post("/api/v1/letters/" + letter + "/send"), null, 200).path("status").asString())
                .isEqualTo("SENT");
        send(company, put("/api/v1/letters/" + letter), letterBody("fr", "Autre texte"), 409);

        String token = linkToken(applicant.email(), "Votre proposition d'embauche", "/signature/");
        // Le lien reste masqué pour l'équipe : personne ne peut signer à la place du candidat.
        assertThat(send(company, get("/api/v1/applications/" + applicant.application()), null, 200)
                .path("messages").toString()).contains("••••••").doesNotContain(token);
        String signing = "/api/v1/public/signatures/" + token;
        JsonNode view = send(null, get(signing), null, 200);
        assertThat(view.path("status").asString()).isEqualTo("VIEWED");
        assertThat(view.path("content").asString()).contains("Salma Bennani");
        assertThat(view.path("maskedEmail").asString()).startsWith(applicant.email().substring(0, 1) + "•••@");
        assertThat(send(company, get(letters), null, 200).path(0).path("status").asString()).isEqualTo("VIEWED");

        send(null, post(signing + "/code"), null, 204);
        String code = code(applicant.email());
        String wrong = code.equals("000000") ? "000001" : "000000";
        assertThat(send(null, post(signing + "/sign"), signature(wrong), 400).path("code").asString())
                .isEqualTo("signature.code_invalid");
        send(null, post(signing + "/sign"), "{\"code\":\"%s\",\"fullName\":\"Salma Bennani\",\"accept\":false}"
                .formatted(code), 400);
        send(null, post(signing + "/sign"), signature(code), 204);

        assertThat(send(null, get(signing), null, 200).path("status").asString()).isEqualTo("SIGNED");
        byte[] signed = mvc.perform(get(signing + "/document")).andReturn().getResponse().getContentAsByteArray();
        assertThat(text(signed)).contains("Certificat de signature électronique", applicant.email(), "Salma Bennani",
                "Yasmine Alaoui").doesNotContain("BROUILLON");
        assertThat(pdf(company, letter)).isEqualTo(signed);
        assertThat(send(null, post(signing + "/sign"), signature(code), 409).path("code").asString())
                .isEqualTo("signature.closed");

        JsonNode application = send(company, get("/api/v1/applications/" + applicant.application()), null, 200);
        assertThat(application.path("status").asString()).isEqualTo("HIRED");
        assertThat(application.path("events")).extracting(e -> e.path("type").asString())
                .contains("LETTER_SENT", "LETTER_SIGNED");
        assertThat(message(company.email(), "Lettre d'offre signée").path("Text").asString())
                .contains("Salma Bennani", "onglet=decision");
        assertThat(linkToken(applicant.email(), "Lettre d'offre signée", "/signature/")).isEqualTo(token);

        // Accès (E2) : la lettre signée fait partie de l'export ; l'effacement la supprime.
        String candidate = application.path("candidate").path("id").asString();
        byte[] export = mvc.perform(as(company, get("/api/v1/candidates/" + candidate + "/export")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(entries(export)).contains("embauche/lettre-signee-1.pdf");
        send(company, org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);
        assertThat(send(company, get(letters), null, 200).path(0).path("content").asString()).isEmpty();
        send(null, get(signing + "/document"), null, 404);
    }

    @Test
    void aDeclinedOrWithdrawnProposalCannotBeSignedAnymore() throws Exception {
        Tenant company = registerCompany("Refus Offre SARL");
        String offer = offer(company, "Technicien", null);

        Applicant declining = applicant(company, offer, "Yassine");
        String first = sendLetter(company, declining, "ar", "عرض **العمل** لكم.");
        String firstSigning = "/api/v1/public/signatures/"
                + linkToken(declining.email(), "عرض التشغيل", "/signature/");
        send(null, post(firstSigning + "/code"), null, 204);
        send(null, post(firstSigning + "/decline"),
                "{\"code\":\"%s\",\"reason\":\"Autre proposition\"}".formatted(code(declining.email())), 204);
        JsonNode declined = send(company, get("/api/v1/applications/" + declining.application() + "/letters"), null,
                200).path(0);
        assertThat(declined.path("status").asString()).isEqualTo("DECLINED");
        assertThat(declined.path("declineReason").asString()).isEqualTo("Autre proposition");
        assertThat(message(company.email(), "Proposition déclinée").path("Text").asString()).contains("Yassine");
        assertThat(pdf(company, first)).startsWith("%PDF".getBytes());

        Applicant rejected = applicant(company, offer, "Nadia");
        String letters = "/api/v1/applications/" + rejected.application() + "/letters";
        String draft = send(company, post(letters), letterBody("fr", "À revoir."), 201).path("id").asString();
        send(company, post("/api/v1/letters/" + draft + "/cancel"), null, 204);
        assertThat(send(company, get(letters), null, 200)).isEmpty();
        sendLetter(company, rejected, "fr", "Proposition pour vous.");
        String signing = "/api/v1/public/signatures/"
                + linkToken(rejected.email(), "Votre proposition d'embauche", "/signature/");
        send(company, post("/api/v1/applications/reject"),
                "{\"ids\":[\"%s\"],\"reason\":\"OTHER\",\"sendEmail\":false}".formatted(rejected.application()), 200);
        JsonNode view = send(null, get(signing), null, 200);
        assertThat(view.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(view.path("content").isNull()).isTrue();
        assertThat(send(null, post(signing + "/code"), null, 409).path("code").asString())
                .isEqualTo("signature.closed");
        send(null, get(signing + "/document"), null, 404);
        send(null, get("/api/v1/public/signatures/forge"), null, 404);
    }

    private String sendLetter(Tenant company, Applicant applicant, String locale, String content) throws Exception {
        String id = send(company, post("/api/v1/applications/" + applicant.application() + "/letters"),
                letterBody(locale, content), 201).path("id").asString();
        send(company, post("/api/v1/letters/" + id + "/send"), null, 200);
        return id;
    }

    private String letterBody(String locale, String content) throws Exception {
        return json.writeValueAsString(Map.of("locale", locale, "content", content,
                "respondBy", LocalDate.now().plusDays(10).toString()));
    }

    private static String signature(String code) {
        return "{\"code\":\"%s\",\"fullName\":\"Salma Bennani\",\"accept\":true}".formatted(code);
    }

    /** Le code à six chiffres reçu par e-mail. */
    private String code(String email) throws Exception {
        String subject = email.startsWith("yassine") ? "رمز" : "Votre code de signature";
        Matcher matcher = Pattern.compile("(?<!\\d)(\\d{6})(?!\\d)")
                .matcher(message(email, subject).path("Text").asString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private byte[] pdf(Tenant company, String letter) throws Exception {
        var response = mvc.perform(as(company, get("/api/v1/letters/" + letter + "/pdf"))).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getContentAsByteArray();
    }

    private static String text(byte[] pdf) throws Exception {
        try (var document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static List<String> entries(byte[] zip) throws Exception {
        List<String> names = new ArrayList<>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                names.add(entry.getName());
            }
        }
        return names;
    }

    private String offer(Tenant company, String title, String managerId) throws Exception {
        String id = send(company, post("/api/v1/offers"), """
                {"title":"%s","description":"Description","language":"fr","city":"Safi","workMode":"ONSITE",
                 "contractType":"CDI"%s}""".formatted(title,
                managerId == null ? "" : ",\"managerId\":\"" + managerId + "\""), 201).path("id").asString();
        send(company, post("/api/v1/offers/" + id + "/publish"), null, 200);
        return id;
    }

    private Applicant applicant(Tenant company, String offerId, String firstName) throws Exception {
        String email = firstName.toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        JsonNode offer = send(company, get("/api/v1/offers/" + offerId), null, 200);
        var form = Map.of("firstName", firstName, "lastName", "Bennani", "email", email, "consent", true,
                "answers", Map.of());
        assertThat(apply(company.slug(), offer.path("slug").asString(), form, PDF).getStatus()).isEqualTo(202);
        for (JsonNode card : send(company, get("/api/v1/offers/" + offerId + "/applications"), null, 200)
                .path("applications")) {
            String id = card.path("id").asString();
            if (send(company, get("/api/v1/applications/" + id), null, 200).path("candidate").path("email")
                    .asString().equals(email)) {
                return new Applicant(id, email);
            }
        }
        throw new AssertionError("Candidature introuvable pour " + email);
    }

    private String participants(String userId) {
        return "{\"participantIds\":[\"%s\"]}".formatted(userId);
    }

    private Member member(Tenant company, String name, String role) throws Exception {
        String email = "embauche-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        String id = send(company, post("/api/v1/users"), json.writeValueAsString(Map.of("email", email,
                "fullName", name, "role", role, "password", "motdepasse-123")), 201).path("id").asString();
        String token = send(null, post("/api/v1/auth/login"),
                json.writeValueAsString(Map.of("email", email, "password", "motdepasse-123")), 200)
                .path("accessToken").asString();
        return new Member(id, email,
                new Tenant(company.companyId(), company.slug(), UUID.fromString(id), email, token, null));
    }
}

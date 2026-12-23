package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.Duration;
import java.util.UUID;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Un cabinet ne transmet un candidat à son client qu'avec son accord, qu'il peut reprendre. */
class SharingIT extends IntegrationTest {

    /** Le cabinet, son client relié, et une candidate qui a postulé chez le cabinet. */
    private record Setup(Tenant agency, Tenant client, String contact, String partnership, String application,
            String document, String email) {
    }

    @Test
    void aClientReceivesAProfileOnlyWithConsentAndLosesItWhenConsentIsWithdrawn() throws Exception {
        Setup setup = linked("Retrait");
        Tenant agency = setup.agency();
        Tenant client = setup.client();

        String share = share(setup, "Solide en Java", 201).path("id").asString();
        assertThat(share(setup, null, 409).path("code").asString()).isEqualTo("sharing.already_shared");
        assertThat(send(client, get("/api/v1/sharing/received"), null, 200)).isEmpty();

        String token = linkToken(setup.email(), "Retrait cabinet souhaite", "/partage/");
        String link = "/api/v1/public/shares/" + token;
        JsonNode offered = send(null, get(link), null, 200);
        assertThat(offered.path("clientName").asString()).isEqualTo("Retrait client");
        assertThat(offered.path("cvFilename").asString()).isEqualTo("cv.pdf");
        assertThat(offered.path("presentation").asString()).isEqualTo("Solide en Java");
        assertThat(mvc.perform(get(link + "/cv")).andReturn().getResponse().getContentAsByteArray()).isEqualTo(PDF);
        send(null, post(link + "/accept"), null, 204);

        JsonNode received = awaitReceived(client, "NEW");
        assertThat(received.path("firstName").asString()).isEqualTo("Salma");
        assertThat(received.path("agencyName").asString()).isEqualTo("Retrait cabinet");
        assertThat(received.path("cvFilename").asString()).isEqualTo("cv.pdf");
        assertThat(message(agency.email(), "Réponse de Salma").path("Text").asString()).contains("a accepté");
        assertThat(send(client, get("/api/v1/sharing/summary"), null, 200).path("newProfiles").asInt()).isEqualTo(1);
        // Une fois acceptée, la demande ne laisse plus télécharger le CV par le lien.
        send(null, get(link + "/cv"), null, 404);

        String offer = publishedOffer(client, "Développeur back-end").path("id").asString();
        String application = send(client, post("/api/v1/sharing/received/" + received.path("id").asString() + "/add"),
                "{\"offerId\":\"" + offer + "\"}", 201).path("applicationId").asString();
        JsonNode added = send(client, get("/api/v1/applications/" + application), null, 200);
        assertThat(added.path("source").asString()).isEqualTo("AGENCY");
        assertThat(added.path("sourceDetail").asString()).isEqualTo("Retrait cabinet");
        assertThat(added.path("documents").size()).isEqualTo(1);
        assertThat(added.path("consents").findValuesAsString("purpose")).containsExactly("AGENCY_SHARING");

        send(null, post(link + "/withdraw"), null, 204);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode gone = send(client, get("/api/v1/applications/" + application), null, 200);
            assertThat(gone.path("candidate").path("anonymized").asBoolean()).isTrue();
            assertThat(gone.path("status").asString()).isEqualTo("WITHDRAWN");
        });
        JsonNode trace = awaitReceived(client, "WITHDRAWN");
        assertThat(trace.path("firstName").isNull()).isTrue();
        assertThat(trace.path("presentation").isNull()).isTrue();
        assertThat(shares(setup).path(0).path("status").asString()).isEqualTo("WITHDRAWN");
        assertThat(send(null, get(link), null, 200).path("status").asString()).isEqualTo("WITHDRAWN");
        // La candidate, elle, reste chez le cabinet.
        assertThat(send(agency, get("/api/v1/applications/" + setup.application()), null, 200)
                .path("candidate").path("anonymized").asBoolean()).isFalse();
    }

    @Test
    void nothingLeavesTheAgencyWithoutAnAcceptedLinkAndAYes() throws Exception {
        Tenant client = registerCompany("Refus client");
        Tenant agency = registerAgency("Refus cabinet");
        String contact = contact(agency, "Refus");
        String partnership = invite(agency, contact, client.slug());
        Setup setup = withCandidate(agency, client, contact, partnership);
        assertThat(share(setup, null, 409).path("code").asString()).isEqualTo("sharing.not_active");
        // Seul le client accepte l'invitation.
        send(agency, post("/api/v1/sharing/partnerships/" + partnership + "/accept"), null, 404);
        send(client, post("/api/v1/sharing/partnerships/" + partnership + "/accept"), null, 200);
        assertThat(send(agency, delete("/api/v1/clients/" + contact), null, 409).path("code").asString())
                .isEqualTo("client.in_use");

        share(setup, null, 201);
        String token = linkToken(setup.email(), "Refus cabinet souhaite", "/partage/");
        send(null, post("/api/v1/public/shares/" + token + "/decline"), null, 204);
        send(null, post("/api/v1/public/shares/" + token + "/accept"), null, 409);
        assertThat(send(client, get("/api/v1/sharing/received"), null, 200)).isEmpty();

        // Un refus n'interdit pas une nouvelle demande ; annulée, elle ne peut plus être acceptée.
        String again = share(setup, null, 201).path("id").asString();
        send(agency, post("/api/v1/sharing/shares/" + again + "/cancel"), null, 204);
        assertThat(shares(setup).findValuesAsString("status")).containsExactly("CANCELLED", "DECLINED");

        // La fin du lien rend la demande en attente sans objet, et ne bloque pas un nouveau lien.
        share(setup, null, 201);
        // Trois demandes, donc trois e-mails : le lien voulu est celui du dernier.
        await().atMost(Duration.ofSeconds(30)).until(() -> subjects(setup.email()).stream()
                .filter(subject -> subject.startsWith("Refus cabinet souhaite")).count() == 3);
        String pending = linkToken(setup.email(), "Refus cabinet souhaite", "/partage/");
        send(client, post("/api/v1/sharing/partnerships/" + partnership + "/end"), null, 200);
        assertThat(shares(setup).path(0).path("unavailable").asBoolean()).isTrue();
        send(null, post("/api/v1/public/shares/" + pending + "/accept"), null, 409);
        assertThat(share(setup, null, 409).path("code").asString()).isEqualTo("sharing.not_active");
        String renewed = invite(agency, contact, client.slug());
        send(client, post("/api/v1/sharing/partnerships/" + renewed + "/accept"), null, 200);
        share(new Setup(agency, client, contact, renewed, setup.application(), setup.document(), setup.email()),
                null, 201);
        assertThat(shares(setup).findValuesAsString("status"))
                .containsExactly("REQUESTED", "CANCELLED", "CANCELLED", "DECLINED");
    }

    @Test
    void aPersonKnownForHerOwnApplicationStaysAndAnErasureReachesTheClient() throws Exception {
        Setup setup = linked("Déjà connue");
        Tenant client = setup.client();
        JsonNode own = publishedOffer(client, "Chef de projet");
        apply(client.slug(), own.path("slug").asString(), form(own, "Salma", setup.email(), "yes"), PDF);

        share(setup, null, 201);
        String token = linkToken(setup.email(), "Déjà connue cabinet souhaite", "/partage/");
        send(null, post("/api/v1/public/shares/" + token + "/accept"), null, 204);
        JsonNode received = awaitReceived(client, "NEW");
        String offer = publishedOffer(client, "Développeur mobile").path("id").asString();
        String application = send(client, post("/api/v1/sharing/received/" + received.path("id").asString() + "/add"),
                "{\"offerId\":\"" + offer + "\"}", 201).path("applicationId").asString();

        // Elle demande au cabinet d'effacer ses données : le client est prévenu.
        String candidate = send(setup.agency(), get("/api/v1/applications/" + setup.application()), null, 200)
                .path("candidate").path("id").asString();
        send(setup.agency(), delete("/api/v1/candidates/" + candidate + "/personal-data"), null, 204);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode shared = send(client, get("/api/v1/applications/" + application), null, 200);
            assertThat(shared.path("status").asString()).isEqualTo("WITHDRAWN");
            assertThat(shared.path("cvDocumentId").isNull()).isTrue();
            assertThat(shared.path("candidate").path("anonymized").asBoolean()).isFalse();
            assertThat(shared.path("otherApplications").size()).isEqualTo(1);
            assertThat(shared.path("documents").size()).isEqualTo(1);
        });
        awaitReceived(client, "WITHDRAWN");
    }

    @Test
    void anotherAgencyOrClientSeesAndChangesNothing() throws Exception {
        Setup setup = linked("Cloison");
        String share = share(setup, "Confidentiel", 201).path("id").asString();
        String token = linkToken(setup.email(), "Cloison cabinet souhaite", "/partage/");
        send(null, post("/api/v1/public/shares/" + token + "/accept"), null, 204);
        String received = awaitReceived(setup.client(), "NEW").path("id").asString();

        Tenant agency = registerAgency("Intrus cabinet");
        Tenant employer = registerCompany("Intrus employeur");
        send(agency, put("/api/v1/clients/" + setup.contact()), "{\"name\":\"Vol\"}", 404);
        send(agency, delete("/api/v1/clients/" + setup.contact()), null, 404);
        send(agency, post("/api/v1/clients/" + setup.contact() + "/invitation"),
                "{\"address\":\"" + employer.slug() + "\"}", 404);
        send(agency, get("/api/v1/applications/" + setup.application() + "/shares"), null, 404);
        send(agency, post("/api/v1/sharing/shares/" + share + "/cancel"), null, 404);
        for (Tenant intruder : new Tenant[] {agency, employer}) {
            assertThat(send(intruder, get("/api/v1/sharing/partnerships"), null, 200)).isEmpty();
            send(intruder, post("/api/v1/sharing/partnerships/" + setup.partnership() + "/end"), null, 404);
            assertThat(send(intruder, get("/api/v1/sharing/received"), null, 200)).isEmpty();
            send(intruder, get("/api/v1/sharing/received/" + received + "/cv"), null, 404);
            send(intruder, post("/api/v1/sharing/received/" + received + "/dismiss"), null, 404);
        }
        // Le client, lui, ne voit ni la demande du cabinet ni sa fiche candidat.
        send(setup.client(), get("/api/v1/applications/" + setup.application() + "/shares"), null, 404);
        send(setup.client(), post("/api/v1/sharing/shares/" + share + "/cancel"), null, 404);
        assertThat(awaitReceived(setup.client(), "NEW").path("presentation").asString()).isEqualTo("Confidentiel");

        // Écarté, le profil est effacé tout de suite chez le client.
        send(setup.client(), post("/api/v1/sharing/received/" + received + "/dismiss"), null, 204);
        assertThat(send(setup.client(), get("/api/v1/sharing/received"), null, 200)).isEmpty();
    }

    @Test
    void anAgencyOrganisesItsOffersByClient() throws Exception {
        Tenant agency = registerAgency("Offres cabinet");
        Tenant employer = registerCompany("Employeur seul");
        send(employer, get("/api/v1/clients"), null, 403);
        String contact = contact(agency, "Banque du Sud");
        assertThat(send(agency, post("/api/v1/clients"), "{\"name\":\"banque du sud\"}", 409).path("code").asString())
                .isEqualTo("client.name_taken");
        String body = """
                {"title":"Comptable","language":"fr","workMode":"ONSITE","contractType":"CDI","clientId":"%s"}""";
        JsonNode offer = send(agency, post("/api/v1/offers"), body.formatted(contact), 201);
        assertThat(offer.path("clientId").asString()).isEqualTo(contact);
        publishedOffer(agency, "Sans client");
        assertThat(send(agency, get("/api/v1/offers?client=" + contact), null, 200).path("items").size()).isEqualTo(1);
        // Un autre cabinet ne peut pas s'y rattacher.
        send(registerAgency("Autre cabinet"), post("/api/v1/offers"), body.formatted(contact), 400);
        assertThat(send(agency, delete("/api/v1/clients/" + contact), null, 409).path("code").asString())
                .isEqualTo("client.in_use");
        send(agency, delete("/api/v1/offers/" + offer.path("id").asString()), null, 204);
        send(agency, delete("/api/v1/clients/" + contact), null, 204);
    }

    private Setup linked(String name) throws Exception {
        Tenant client = registerCompany(name + " client");
        Tenant agency = registerAgency(name + " cabinet");
        String contact = contact(agency, name);
        String partnership = invite(agency, contact, "http://localhost:3001/" + client.slug());
        message(client.email(), name + " cabinet souhaite vous proposer");
        send(client, post("/api/v1/sharing/partnerships/" + partnership + "/accept"), null, 200);
        return withCandidate(agency, client, contact, partnership);
    }

    private Setup withCandidate(Tenant agency, Tenant client, String contact, String partnership) throws Exception {
        JsonNode offer = publishedOffer(agency, "Développeur Java");
        String email = "salma-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
        assertThat(apply(agency.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        JsonNode card = send(agency, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0);
        String application = card.path("id").asString();
        String document = send(agency, get("/api/v1/applications/" + application), null, 200)
                .path("cvDocumentId").asString();
        return new Setup(agency, client, contact, partnership, application, document, email);
    }

    private String contact(Tenant agency, String name) throws Exception {
        return send(agency, post("/api/v1/clients"), "{\"name\":\"" + name + "\"}", 201).path("id").asString();
    }

    private String invite(Tenant agency, String contact, String address) throws Exception {
        return send(agency, post("/api/v1/clients/" + contact + "/invitation"),
                "{\"address\":\"" + address + "\"}", 201).path("id").asString();
    }

    private JsonNode share(Setup setup, String presentation, int status) throws Exception {
        String body = "{\"partnershipId\":\"%s\",\"documentId\":\"%s\"%s}".formatted(setup.partnership(),
                setup.document(),
                presentation == null ? "" : ",\"presentation\":" + json.writeValueAsString(presentation));
        return send(setup.agency(), post("/api/v1/applications/" + setup.application() + "/shares"), body, status);
    }

    private JsonNode shares(Setup setup) throws Exception {
        return send(setup.agency(), get("/api/v1/applications/" + setup.application() + "/shares"), null, 200);
    }

    /** Le premier profil reçu, quand il a cet état : la transmission passe par une tâche de fond. */
    private JsonNode awaitReceived(Tenant client, String status) throws Exception {
        JsonNode[] found = new JsonNode[1];
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            JsonNode first = send(client, get("/api/v1/sharing/received"), null, 200).path(0);
            assertThat(first.path("status").asString()).isEqualTo(status);
            found[0] = first;
        });
        return found[0];
    }
}

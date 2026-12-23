package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;

/**
 * Entretiens de bout en bout, avec un vrai serveur d'agendas CalDAV (Radicale) : le critère de recette
 * « un entretien à trois intervenants est planifié et reste cohérent après modification d'un agenda
 * externe ».
 */
class InterviewIT extends IntegrationTest {

    private static final GenericContainer<?> CALDAV = new GenericContainer<>("tomsquest/docker-radicale:3.9.4.0")
            .withCopyFileToContainer(MountableFile.forHostPath("../infra/radicale/config"), "/config/config")
            .withCopyFileToContainer(MountableFile.forHostPath("../infra/radicale/users"), "/config/users")
            .withExposedPorts(5232)
            .waitingFor(Wait.forListeningPort());

    static {
        CALDAV.start();
    }

    private static final String PASSWORD = "agenda-demo";
    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    /** Un intervenant : son jeton, son compte sur le serveur d'agendas et l'adresse de son agenda. */
    private record Member(UUID id, Tenant session, String account, String calendar) {
    }

    @Test
    void threeInterviewersStayCoherentWhenACalendarIsChangedOutsideTalentHub() throws Exception {
        Tenant company = registerCompany("Atlas Entretiens");
        Member admin = connect(new Member(company.adminId(), company, "yasmine", calendar("yasmine")));
        Member omar = connect(member(company, "Omar Tazi", "HIRING_MANAGER", "omar"));
        Member lina = connect(member(company, "Lina Chraibi", "RECRUITER", "lina"));
        LocalDate monday = LocalDate.now(ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        addEvent(omar, "reunion-" + UUID.randomUUID(), at(monday, 10, 0), at(monday, 12, 0));

        // La découverte retrouve l'agenda à partir de la seule adresse du serveur.
        var found = send(company, post("/api/v1/me/agenda/discover"), body(Map.of("address", server(),
                "username", "yasmine", "password", PASSWORD)), 200);
        assertThat(found).anySatisfy(c -> assertThat(c.path("url").asString()).isEqualTo(admin.calendar()));

        String candidate = email("salma");
        String applicationId = application(company, candidate);
        String interviews = "/api/v1/applications/" + applicationId + "/interviews";
        List<Map<String, Object>> team = team(admin, omar, lina);

        // Les créneaux proposés tiennent compte des trois agendas.
        var suggestions = send(company, post(interviews + "/suggestions"),
                body(Map.of("participants", team, "durationMinutes", 60, "from", monday.toString())), 200);
        assertThat(suggestions.path("calendars")).hasSize(3).allSatisfy(c -> {
            assertThat(c.path("connected").asBoolean()).isTrue();
            assertThat(c.path("reachable").asBoolean()).isTrue();
        });
        assertThat(suggestions.path("slots")).isNotEmpty().noneSatisfy(s -> assertThat(overlaps(s,
                at(monday, 10, 0), at(monday, 12, 0))).isTrue());

        var interview = send(company, post(interviews), body(Map.of("participants", team, "mode", "VIDEO",
                "durationMinutes", 60, "slots", List.of(at(monday, 14, 0), at(monday, 16, 0)))), 201);
        String id = interview.path("id").asString();
        assertThat(interview.path("status").asString()).isEqualTo("PROPOSED");
        assertThat(interview.path("location").asString()).startsWith("https://meet.jit.si/talenthub-");

        // Le candidat choisit avec son lien personnel, sans compte.
        String token = trackingToken(candidate, "Choisissez votre créneau");
        var meetings = send(null, get("/api/v1/public/tracking/" + token + "/interviews"), null, 200);
        var offered = meetings.path("interviews").path(0);
        assertThat(offered.path("slots")).hasSize(2);
        assertThat(offered.path("location").isNull()).as("le lien n'est donné qu'une fois confirmé").isTrue();
        send(null, post("/api/v1/public/tracking/" + token + "/interviews/" + id + "/choose"), body(Map.of(
                "slotId", offered.path("slots").path(0).path("id").asString(), "timeZone", "Europe/Paris")), 204);

        // L'événement est écrit dans les trois agendas, et le candidat reçoit une invitation.
        for (Member member : List.of(admin, omar, lina)) {
            awaitEvent(member, id, at(monday, 14, 0));
        }
        var confirmation = message(candidate, "Entretien confirmé");
        assertThat(confirmation.path("Attachments")).anySatisfy(a -> assertThat(a.path("ContentType").asString())
                .startsWith("text/calendar"));
        var invitation = mvc.perform(get("/api/v1/public/tracking/" + token + "/interviews/" + id + "/calendar.ics"))
                .andReturn().getResponse();
        assertThat(invitation.getContentAsString()).contains("BEGIN:VEVENT", "DTSTART:" + UTC.format(
                at(monday, 14, 0)));

        // Omar déplace l'entretien dans son propre agenda : TalentHub le voit et ne change rien tout seul.
        move(omar, id, at(monday.plusDays(1), 14, 0));
        interview = send(company, post("/api/v1/interviews/" + id + "/sync"), null, 200);
        assertThat(interview.path("attention").asString()).isEqualTo("EVENT_MOVED");
        assertThat(participant(interview, omar).path("calendarState").asString()).isEqualTo("MOVED");
        assertThat(participant(interview, omar).path("observedStart").asString())
                .isEqualTo(at(monday.plusDays(1), 14, 0).toString());
        assertThat(interview.path("startsAt").asString()).isEqualTo(at(monday, 14, 0).toString());

        // Lina est prise à cette heure-là : le nouvel horaire ne peut pas être suivi.
        String busy = "atelier-" + UUID.randomUUID();
        addEvent(lina, busy, at(monday.plusDays(1), 14, 0), at(monday.plusDays(1), 15, 0));
        var tooBusy = send(company, post("/api/v1/interviews/" + id + "/accept-change"),
                body(Map.of("userId", omar.id())), 409);
        assertThat(tooBusy.path("code").asString()).isEqualTo("interview.new_time_busy");
        assertThat(http(lina.account(), "DELETE", lina.calendar() + busy + ".ics", null, null).statusCode())
                .isIn(200, 204);

        // Le recruteur accepte le nouvel horaire : les autres agendas suivent et le candidat est prévenu.
        interview = send(company, post("/api/v1/interviews/" + id + "/accept-change"),
                body(Map.of("userId", omar.id())), 200);
        assertThat(interview.path("startsAt").asString()).isEqualTo(at(monday.plusDays(1), 14, 0).toString());
        assertThat(interview.path("attention").isNull()).isTrue();
        for (Member member : List.of(admin, omar, lina)) {
            awaitEvent(member, id, at(monday.plusDays(1), 14, 0));
        }
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(subjects(candidate))
                .filteredOn(s -> s.startsWith("Entretien confirmé")).hasSize(2));

        // Un nouvel événement chevauche l'entretien chez Lina : signalé, puis accepté en connaissance.
        addEvent(lina, "urgence-" + UUID.randomUUID(), at(monday.plusDays(1), 14, 30), at(monday.plusDays(1), 15, 30));
        interview = send(company, post("/api/v1/interviews/" + id + "/sync"), null, 200);
        assertThat(interview.path("attention").asString()).isEqualTo("CONFLICT");
        assertThat(participant(interview, lina).path("conflicts")).hasSize(1);
        send(company, post("/api/v1/interviews/" + id + "/keep"), null, 200);
        interview = send(company, post("/api/v1/interviews/" + id + "/sync"), null, 200);
        assertThat(interview.path("attention").isNull()).isTrue();

        // Yasmine supprime l'événement de son agenda : signalé, et « garder » le réécrit.
        assertThat(http("yasmine", "DELETE", eventUrl(admin, id), null, null).statusCode()).isIn(200, 204);
        interview = send(company, post("/api/v1/interviews/" + id + "/sync"), null, 200);
        assertThat(interview.path("attention").asString()).isEqualTo("EVENT_DELETED");
        send(company, post("/api/v1/interviews/" + id + "/keep"), null, 200);
        awaitEvent(admin, id, at(monday.plusDays(1), 14, 0));

        // Omar relie un autre agenda : l'entretien déjà prévu y apparaît.
        omar = connect(new Member(omar.id(), omar.session(), omar.account(), calendar("omar")));
        awaitEvent(omar, id, at(monday.plusDays(1), 14, 0));

        // Candidature refusée : l'entretien est annulé et retiré des agendas.
        send(company, post("/api/v1/applications/reject"), body(Map.of("ids", List.of(applicationId), "reason",
                "OTHER", "sendEmail", false)), 200);
        for (Member member : List.of(admin, omar, lina)) {
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(
                    http(member.account(), "GET", eventUrl(member, id), null, null).statusCode()).isEqualTo(404));
        }
        assertThat(send(company, get("/api/v1/interviews/" + id), null, 200).path("status").asString())
                .isEqualTo("CANCELLED");
        message(candidate, "Entretien annulé");
    }

    @Test
    void aSlotTakenBeforeTheCandidateAnswersCannotBeConfirmed() throws Exception {
        Tenant company = registerCompany("Créneaux Pris");
        Member admin = connect(new Member(company.adminId(), company, "karim", calendar("karim")));
        LocalDate monday = LocalDate.now(ZONE).with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        String candidate = email("nadia");
        String applicationId = application(company, candidate);
        String interviews = "/api/v1/applications/" + applicationId + "/interviews";
        List<Map<String, Object>> team = team(admin);
        var request = Map.of("participants", team, "mode", "PHONE", "durationMinutes", 30,
                "slots", List.of(at(monday, 9, 0)));
        String id = send(company, post(interviews), body(request), 201).path("id").asString();

        // Ce créneau est retenu tant que la candidate n'a pas répondu : impossible de le proposer deux fois.
        String other = application(company, email("sara"));
        send(company, post("/api/v1/applications/" + other + "/interviews"), body(request), 409);

        // Une personne d'une autre entreprise ne peut pas être intervenante.
        Tenant stranger = registerCompany("Autre Entreprise");
        send(company, post(interviews), body(Map.of("participants",
                List.of(Map.of("userId", stranger.adminId(), "mandatory", true)), "mode", "PHONE",
                "durationMinutes", 30, "slots", List.of(at(monday, 11, 0)))), 400);

        // L'agenda se remplit après la proposition : la confirmation est refusée.
        addEvent(admin, "occupe-" + UUID.randomUUID(), at(monday, 8, 30), at(monday, 9, 30));
        String token = trackingToken(candidate, "Choisissez votre créneau");
        var meetings = send(null, get("/api/v1/public/tracking/" + token + "/interviews"), null, 200);
        assertThat(meetings.path("interviews").path(0).path("slots")).as("créneau occupé masqué").isEmpty();
        String slot = send(company, get("/api/v1/interviews/" + id), null, 200).path("slots").path(0).path("id")
                .asString();
        var refused = send(null, post("/api/v1/public/tracking/" + token + "/interviews/" + id + "/choose"),
                body(Map.of("slotId", slot)), 409);
        assertThat(refused.path("code").asString()).isEqualTo("interview.slot_taken");
        var interview = send(company, get("/api/v1/interviews/" + id), null, 200);
        assertThat(interview.path("slots").path(0).path("status").asString()).isEqualTo("UNAVAILABLE");
        assertThat(interview.path("attention").asString()).isEqualTo("NO_SLOT_LEFT");

        // Nouveaux créneaux, puis la candidate répond qu'aucun ne lui convient.
        interview = send(company, post("/api/v1/interviews/" + id + "/slots"),
                body(Map.of("slots", List.of(at(monday, 11, 0)))), 200);
        assertThat(interview.path("attention").isNull()).isTrue();
        send(null, post("/api/v1/public/tracking/" + token + "/interviews/" + id + "/decline"),
                body(Map.of("message", "Je suis libre seulement le mercredi")), 204);
        interview = send(company, get("/api/v1/interviews/" + id), null, 200);
        assertThat(interview.path("attention").asString()).isEqualTo("SLOTS_DECLINED");
        assertThat(interview.path("candidateMessage").asString()).contains("mercredi");

        // Sans pouvoir lire un agenda obligatoire, aucun créneau n'est proposé.
        assertThat(http("karim", "DELETE", admin.calendar(), null, null).statusCode()).isIn(200, 204);
        var suggestions = send(company, post(interviews + "/suggestions"),
                body(Map.of("participants", team, "durationMinutes", 30)), 200);
        assertThat(suggestions.path("slots")).isEmpty();
        assertThat(suggestions.path("calendars").path(0).path("reachable").asBoolean()).isFalse();
        assertThat(send(company, get("/api/v1/me/agenda"), null, 200).path("calendar").path("status").asString())
                .isEqualTo("ERROR");
    }

    // --- Préparation ---

    private String application(Tenant company, String email) throws Exception {
        var offer = publishedOffer(company, "Ingénieur " + UUID.randomUUID().toString().substring(0, 6));
        assertThat(apply(company.slug(), offer.path("slug").asString(), form(offer, "Salma", email, "yes"), PDF)
                .getStatus()).isEqualTo(202);
        return send(company, get("/api/v1/offers/" + offer.path("id").asString() + "/applications"), null, 200)
                .path("applications").path(0).path("id").asString();
    }

    private static String email(String name) {
        return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@exemple.ma";
    }

    private Member member(Tenant company, String name, String role, String account) throws Exception {
        String email = email(account);
        String userId = send(company, post("/api/v1/users"), body(Map.of("email", email, "fullName", name,
                "role", role, "password", "motdepasse-123")), 201).path("id").asString();
        var session = send(null, post("/api/v1/auth/login"),
                body(Map.of("email", email, "password", "motdepasse-123")), 200);
        Tenant as = new Tenant(company.companyId(), company.slug(), UUID.fromString(userId), email,
                session.path("accessToken").asString(), null);
        return new Member(UUID.fromString(userId), as, account, calendar(account));
    }

    private Member connect(Member member) throws Exception {
        var agenda = send(member.session(), put("/api/v1/me/agenda/calendar"), body(Map.of("url",
                member.calendar(), "username", member.account(), "password", PASSWORD)), 200);
        assertThat(agenda.path("calendar").path("status").asString()).isEqualTo("CONNECTED");
        return member;
    }

    private static List<Map<String, Object>> team(Member... members) {
        List<Map<String, Object>> team = new ArrayList<>();
        for (Member member : members) {
            team.add(Map.of("userId", member.id(), "mandatory", true));
        }
        return team;
    }

    private String body(Object value) {
        return json.writeValueAsString(value);
    }

    private static Instant at(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(ZONE).toInstant();
    }

    private static boolean overlaps(JsonNode slot, Instant from, Instant to) {
        return Instant.parse(slot.path("start").asString()).isBefore(to)
                && from.isBefore(Instant.parse(slot.path("end").asString()));
    }

    private static JsonNode participant(JsonNode interview, Member member) {
        for (JsonNode participant : interview.path("participants")) {
            if (participant.path("userId").asString().equals(member.id().toString())) {
                return participant;
            }
        }
        throw new AssertionError("Intervenant absent : " + member.account());
    }

    // --- Serveur d'agendas, comme le ferait le logiciel d'agenda de l'intervenant ---

    private static String server() {
        return "http://" + CALDAV.getHost() + ":" + CALDAV.getMappedPort(5232) + "/";
    }

    /** Crée un agenda neuf sur le compte et rend son adresse. */
    private static String calendar(String account) throws Exception {
        String url = server() + account + "/" + UUID.randomUUID().toString().substring(0, 8) + "/";
        String body = """
                <?xml version="1.0" encoding="utf-8"?>
                <C:mkcalendar xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
                  <D:set><D:prop>
                    <D:displayname>Travail</D:displayname>
                    <C:supported-calendar-component-set><C:comp name="VEVENT"/></C:supported-calendar-component-set>
                  </D:prop></D:set>
                </C:mkcalendar>""";
        assertThat(http(account, "MKCALENDAR", url, body, "application/xml").statusCode()).isEqualTo(201);
        return url;
    }

    private static void addEvent(Member member, String uid, Instant start, Instant end) throws Exception {
        String ics = String.join("\r\n", "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Agenda//FR", "BEGIN:VEVENT",
                "UID:" + uid, "DTSTAMP:" + UTC.format(Instant.now()), "DTSTART:" + UTC.format(start),
                "DTEND:" + UTC.format(end), "SUMMARY:Occupé", "END:VEVENT", "END:VCALENDAR", "");
        assertThat(http(member.account(), "PUT", member.calendar() + uid + ".ics", ics, "text/calendar").statusCode())
                .isIn(201, 204);
    }

    private static String eventUrl(Member member, String interviewId) {
        return member.calendar() + "talenthub-" + interviewId + ".ics";
    }

    /** Déplace l'événement de l'entretien, comme on le ferait à la souris dans son agenda. */
    private static void move(Member member, String interviewId, Instant start) throws Exception {
        var current = http(member.account(), "GET", eventUrl(member, interviewId), null, null);
        assertThat(current.statusCode()).isEqualTo(200);
        String moved = current.body()
                .replaceAll("DTSTART[^\r\n]*", "DTSTART:" + UTC.format(start))
                .replaceAll("DTEND[^\r\n]*", "DTEND:" + UTC.format(start.plus(Duration.ofHours(1))));
        assertThat(http(member.account(), "PUT", eventUrl(member, interviewId), moved, "text/calendar").statusCode())
                .isIn(201, 204);
    }

    private static void awaitEvent(Member member, String interviewId, Instant start) {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            var response = http(member.account(), "GET", eventUrl(member, interviewId), null, null);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("DTSTART:" + UTC.format(start));
        });
    }

    private static HttpResponse<String> http(String account, String method, String url, String body, String type)
            throws Exception {
        String credentials = Base64.getEncoder()
                .encodeToString((account + ":" + PASSWORD).getBytes(StandardCharsets.UTF_8));
        var request = HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Basic " + credentials)
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (type != null) {
            request.header("Content-Type", type + "; charset=utf-8");
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    // --- E-mails reçus (Mailpit) ---

    private List<String> subjects(String to) throws Exception {
        List<String> subjects = new ArrayList<>();
        read(mailpit("/api/v1/search?query=to:" + to)).path("messages")
                .forEach(m -> subjects.add(m.path("Subject").asString()));
        return subjects;
    }

    /** Attend l'e-mail dont le sujet commence ainsi, et le rend en entier. */
    private JsonNode message(String to, String subject) throws Exception {
        List<String> found = new ArrayList<>();
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            found.clear();
            read(mailpit("/api/v1/search?query=to:" + to)).path("messages").forEach(m -> {
                if (m.path("Subject").asString().startsWith(subject)) {
                    found.add(m.path("ID").asString());
                }
            });
            assertThat(found).isNotEmpty();
        });
        return read(mailpit("/api/v1/message/" + found.getFirst()));
    }

    private String trackingToken(String to, String subject) throws Exception {
        Matcher matcher = Pattern.compile("/suivi/([A-Za-z0-9._~-]+)").matcher(message(to, subject).path("Text")
                .asString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private static String mailpit(String path) throws Exception {
        URI uri = URI.create("http://" + MAILPIT.getHost() + ":" + MAILPIT.getMappedPort(8025) + path);
        return HTTP.send(HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).body();
    }
}

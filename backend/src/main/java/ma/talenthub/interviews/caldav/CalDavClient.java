package ma.talenthub.interviews.caldav;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * Client CalDAV (RFC 4791), le protocole standard des agendas : Nextcloud, Zimbra, iCloud, Fastmail,
 * Radicale… Lecture d'une période, écriture et suppression d'événements, découverte des agendas.
 */
@Component
public class CalDavClient {

    public record Credentials(String username, String password) {
    }

    public record CalendarInfo(String url, String name) {
    }

    /** Un événement tel que le serveur le stocke. */
    public record Resource(String url, String etag, String ics) {
    }

    private static final Logger log = LoggerFactory.getLogger(CalDavClient.class);
    private static final String DAV = "DAV:";
    private static final String CALDAV = "urn:ietf:params:xml:ns:caldav";
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final UrlGuard guard;
    private final CalendarProperties properties;
    // Les redirections sont suivies à la main, seulement vers le même serveur.
    // HTTP/1.1 sans tentative de passage en HTTP/2, que certains serveurs d'agenda supportent mal.
    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(java.time.Duration.ofSeconds(5))
            .build();

    CalDavClient(UrlGuard guard, CalendarProperties properties) {
        this.guard = guard;
        this.properties = properties;
    }

    /**
     * Agendas accessibles depuis l'adresse saisie : celle d'un agenda, ou celle du serveur (les agendas
     * sont alors retrouvés par la découverte standard).
     */
    public List<CalendarInfo> discover(String address, Credentials credentials) {
        URI start = guard.parse(address);
        Listing props = propfind(start, credentials, 0);
        if (props == null) {
            start = start.resolve("/.well-known/caldav");
            props = propfind(start, credentials, 0);
        }
        if (props == null) {
            throw new CalDavException(CalDavException.Reason.NOT_FOUND, "Aucun agenda à cette adresse");
        }
        Entry self = props.entries().getFirst();
        if (self.calendar()) {
            return List.of(new CalendarInfo(directory(props.base()).toString(), self.name(props.base())));
        }
        URI home = self.href("calendar-home-set", props.base());
        if (home == null) {
            URI principal = self.href("current-user-principal", props.base());
            if (principal != null) {
                Listing account = propfind(principal, credentials, 0);
                home = account == null ? null : account.entries().getFirst().href("calendar-home-set", account.base());
            }
        }
        Listing listing = propfind(home != null ? home : props.base(), credentials, 1);
        if (listing == null) {
            throw new CalDavException(CalDavException.Reason.NOT_FOUND, "Aucun agenda à cette adresse");
        }
        List<CalendarInfo> calendars = new ArrayList<>();
        for (Entry entry : listing.entries()) {
            if (entry.calendar()) {
                URI url = directory(sameServer(listing.base(), entry.href()));
                calendars.add(new CalendarInfo(url.toString(), entry.name(url)));
            }
        }
        if (calendars.isEmpty()) {
            throw new CalDavException(CalDavException.Reason.NOT_A_CALENDAR, "Aucun agenda sur ce compte");
        }
        return calendars;
    }

    /** Vérifie que l'adresse est bien un agenda accessible avec ces identifiants. */
    public CalendarInfo describe(String calendarUrl, Credentials credentials) {
        URI url = directory(guard.parse(calendarUrl));
        Listing props = propfind(url, credentials, 0);
        if (props == null || !props.entries().getFirst().calendar()) {
            throw new CalDavException(CalDavException.Reason.NOT_A_CALENDAR, "Cette adresse n'est pas un agenda");
        }
        return new CalendarInfo(directory(props.base()).toString(), props.entries().getFirst().name(props.base()));
    }

    /** Les événements qui touchent la période (les répétitions comprises). */
    public List<Resource> events(String calendarUrl, Credentials credentials, Instant from, Instant to) {
        URI url = guard.check(URI.create(calendarUrl));
        String body = """
                <?xml version="1.0" encoding="utf-8"?>
                <C:calendar-query xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
                  <D:prop><D:getetag/><C:calendar-data/></D:prop>
                  <C:filter>
                    <C:comp-filter name="VCALENDAR">
                      <C:comp-filter name="VEVENT">
                        <C:time-range start="%s" end="%s"/>
                      </C:comp-filter>
                    </C:comp-filter>
                  </C:filter>
                </C:calendar-query>
                """.formatted(UTC.format(from), UTC.format(to));
        HttpResponse<byte[]> response = send(request(url, credentials).header("Depth", "1")
                .header("Content-Type", "application/xml; charset=utf-8")
                .method("REPORT", HttpRequest.BodyPublishers.ofString(body)));
        expect(response, 207);
        List<Resource> events = new ArrayList<>();
        NodeList responses = xml(response.body()).getElementsByTagNameNS(DAV, "response");
        for (int i = 0; i < responses.getLength(); i++) {
            Element item = (Element) responses.item(i);
            String href = text(item, DAV, "href");
            String data = text(item, CALDAV, "calendar-data");
            if (href != null && data != null && !data.isBlank()) {
                events.add(new Resource(sameServer(url, href).toString(), text(item, DAV, "getetag"), data));
            }
        }
        return events;
    }

    /** Un événement précis, ou vide s'il n'existe plus. */
    public Optional<Resource> get(String resourceUrl, Credentials credentials) {
        URI url = guard.check(URI.create(resourceUrl));
        HttpResponse<byte[]> response = send(request(url, credentials).GET());
        if (response.statusCode() == 404 || response.statusCode() == 410) {
            return Optional.empty();
        }
        expect(response, 200);
        return Optional.of(new Resource(resourceUrl, response.headers().firstValue("ETag").orElse(null),
                new String(response.body(), StandardCharsets.UTF_8)));
    }

    /**
     * Écrit un événement. {@code etag} nul : écriture dans tous les cas ; sinon, refusée si quelqu'un
     * l'a modifié entre-temps.
     *
     * @return la nouvelle version (ETag), ou {@code null} si le serveur ne l'indique pas
     */
    public String put(String resourceUrl, Credentials credentials, String ics, String etag) {
        URI url = guard.check(URI.create(resourceUrl));
        HttpRequest.Builder request = request(url, credentials)
                .header("Content-Type", "text/calendar; charset=utf-8")
                .PUT(HttpRequest.BodyPublishers.ofString(ics, StandardCharsets.UTF_8));
        if (etag != null) {
            request.header("If-Match", etag);
        }
        HttpResponse<byte[]> response = send(request);
        if (response.statusCode() == 412) {
            throw new CalDavException(CalDavException.Reason.CHANGED_MEANWHILE,
                    "L'événement a été modifié dans l'agenda");
        }
        expect(response, 200, 201, 204);
        return response.headers().firstValue("ETag").orElse(null);
    }

    public void delete(String resourceUrl, Credentials credentials) {
        URI url = guard.check(URI.create(resourceUrl));
        HttpResponse<byte[]> response = send(request(url, credentials).DELETE());
        if (response.statusCode() != 404 && response.statusCode() != 410) {
            expect(response, 200, 202, 204);
        }
    }

    // --- PROPFIND ---

    private record Entry(String href, boolean calendar, String displayName, Element element) {

        String name(URI url) {
            if (displayName != null && !displayName.isBlank()) {
                return displayName.strip();
            }
            String path = url.getPath().replaceAll("/+$", "");
            return path.substring(path.lastIndexOf('/') + 1);
        }

        URI href(String property, URI base) {
            NodeList found = element.getElementsByTagNameNS("*", property);
            if (found.getLength() == 0) {
                return null;
            }
            String value = text((Element) found.item(0), DAV, "href");
            return value == null ? null : sameServer(base, value);
        }
    }

    private record Listing(URI base, List<Entry> entries) {
    }

    /** {@code null} si l'adresse n'existe pas ou ne parle pas WebDAV. */
    private Listing propfind(URI url, Credentials credentials, int depth) {
        String body = """
                <?xml version="1.0" encoding="utf-8"?>
                <D:propfind xmlns:D="DAV:" xmlns:C="urn:ietf:params:xml:ns:caldav">
                  <D:prop>
                    <D:resourcetype/><D:displayname/><D:current-user-principal/><C:calendar-home-set/>
                    <C:supported-calendar-component-set/>
                  </D:prop>
                </D:propfind>
                """;
        URI target = url;
        HttpResponse<byte[]> response = null;
        for (int hop = 0; hop < 4; hop++) {
            response = send(request(target, credentials).header("Depth", String.valueOf(depth))
                    .header("Content-Type", "application/xml; charset=utf-8")
                    .method("PROPFIND", HttpRequest.BodyPublishers.ofString(body)));
            int status = response.statusCode();
            if (status != 301 && status != 302 && status != 307 && status != 308) {
                break;
            }
            String location = response.headers().firstValue("Location")
                    .orElseThrow(() -> new CalDavException(CalDavException.Reason.INVALID_RESPONSE,
                            "Redirection sans adresse"));
            target = sameServer(target, location);
        }
        if (response.statusCode() == 404 || response.statusCode() == 405) {
            return null;
        }
        expect(response, 207);
        List<Entry> entries = new ArrayList<>();
        NodeList responses = xml(response.body()).getElementsByTagNameNS(DAV, "response");
        for (int i = 0; i < responses.getLength(); i++) {
            Element item = (Element) responses.item(i);
            NodeList types = item.getElementsByTagNameNS(DAV, "resourcetype");
            boolean calendar = types.getLength() > 0
                    && ((Element) types.item(0)).getElementsByTagNameNS(CALDAV, "calendar").getLength() > 0
                    && supportsEvents(item);
            entries.add(new Entry(text(item, DAV, "href"), calendar, text(item, DAV, "displayname"), item));
        }
        if (entries.isEmpty()) {
            throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE, "Réponse vide du serveur d'agenda");
        }
        return new Listing(target, entries);
    }

    private static boolean supportsEvents(Element item) {
        NodeList components = item.getElementsByTagNameNS(CALDAV, "comp");
        if (components.getLength() == 0) {
            return true;
        }
        for (int i = 0; i < components.getLength(); i++) {
            if ("VEVENT".equalsIgnoreCase(((Element) components.item(i)).getAttribute("name"))) {
                return true;
            }
        }
        return false;
    }

    // --- HTTP et XML ---

    private HttpRequest.Builder request(URI url, Credentials credentials) {
        String token = Base64.getEncoder().encodeToString(
                (credentials.username() + ":" + credentials.password()).getBytes(StandardCharsets.UTF_8));
        return HttpRequest.newBuilder(url)
                .timeout(properties.requestTimeout())
                .header("Authorization", "Basic " + token)
                .header("User-Agent", "TalentHub/1.0 (CalDAV)");
    }

    private HttpResponse<byte[]> send(HttpRequest.Builder builder) {
        HttpRequest request = builder.build();
        try {
            try {
                return exchange(request);
            } catch (HttpTimeoutException e) {
                throw e;
            } catch (IOException e) {
                // Connexion coupée par le serveur : nos requêtes (lecture, PUT, DELETE) se rejouent sans risque.
                log.debug("Nouvel essai après {}", e.toString());
                return exchange(request);
            }
        } catch (IOException e) {
            log.warn("Serveur d'agenda {} injoignable : {}", request.uri().getHost(), e.toString());
            throw new CalDavException(CalDavException.Reason.UNREACHABLE, "Serveur d'agenda injoignable", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CalDavException(CalDavException.Reason.UNREACHABLE, "Échange interrompu", e);
        }
    }

    private HttpResponse<byte[]> exchange(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            byte[] bytes = body.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) {
                throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE,
                        "Réponse trop volumineuse du serveur d'agenda");
            }
            return new Buffered(response, bytes);
        }
    }

    /** La réponse, avec son corps déjà lu (et borné). */
    private record Buffered(HttpResponse<InputStream> source, byte[] body) implements HttpResponse<byte[]> {

        @Override
        public int statusCode() {
            return source.statusCode();
        }

        @Override
        public HttpRequest request() {
            return source.request();
        }

        @Override
        public Optional<HttpResponse<byte[]>> previousResponse() {
            return Optional.empty();
        }

        @Override
        public java.net.http.HttpHeaders headers() {
            return source.headers();
        }

        @Override
        public Optional<javax.net.ssl.SSLSession> sslSession() {
            return source.sslSession();
        }

        @Override
        public URI uri() {
            return source.uri();
        }

        @Override
        public HttpClient.Version version() {
            return source.version();
        }
    }

    private static void expect(HttpResponse<?> response, int... statuses) {
        int status = response.statusCode();
        for (int expected : statuses) {
            if (status == expected) {
                return;
            }
        }
        if (status == 401 || status == 403) {
            throw new CalDavException(CalDavException.Reason.UNAUTHORIZED, "Identifiants refusés par l'agenda");
        }
        if (status == 404 || status == 410) {
            throw new CalDavException(CalDavException.Reason.NOT_FOUND, "Agenda introuvable à cette adresse");
        }
        throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE,
                "Réponse inattendue du serveur d'agenda (" + status + ")");
    }

    /** Une adresse renvoyée par le serveur ne peut désigner que ce même serveur. */
    private static URI sameServer(URI base, String href) {
        URI resolved = base.resolve(href.strip());
        boolean same = resolved.getHost() != null && resolved.getHost().equalsIgnoreCase(base.getHost())
                && (resolved.getPort() == base.getPort() || resolved.getPort() == -1);
        if (!same) {
            throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE,
                    "Le serveur d'agenda renvoie vers une autre adresse");
        }
        return resolved;
    }

    private static URI directory(URI url) {
        return url.getPath().endsWith("/") ? url : URI.create(url + "/");
    }

    /** XML sans DTD ni entités externes : la réponse vient d'un serveur choisi par un utilisateur. */
    private static Document xml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        } catch (ParserConfigurationException | SAXException | IOException e) {
            throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE, "Réponse illisible de l'agenda", e);
        }
    }

    private static String text(Element parent, String namespace, String name) {
        NodeList found = parent.getElementsByTagNameNS(namespace, name);
        return found.getLength() == 0 ? null : found.item(0).getTextContent();
    }
}

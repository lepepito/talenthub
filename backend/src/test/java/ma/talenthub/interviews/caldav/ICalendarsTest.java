package ma.talenthub.interviews.caldav;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ICalendarsTest {

    private static final ZoneId PARIS = ZoneId.of("Europe/Paris");
    private static final Instant FROM = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2027-03-01T00:00:00Z");

    private static List<ICalendars.Event> read(String events) {
        return ICalendars.read("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//test//FR\r\n" + events
                + "END:VCALENDAR\r\n", PARIS, FROM, TO);
    }

    private static String event(String... lines) {
        return "BEGIN:VEVENT\r\nDTSTAMP:20270101T000000Z\r\n" + String.join("\r\n", lines) + "\r\nEND:VEVENT\r\n";
    }

    private static Instant at(String text) {
        return Instant.parse(text);
    }

    @Test
    void transparentAndCancelledEventsDoNotKeepAPersonBusy() {
        var events = read(event("UID:a", "DTSTART:20270111T090000Z", "DTEND:20270111T100000Z")
                + event("UID:b", "DTSTART:20270111T110000Z", "DTEND:20270111T120000Z", "TRANSP:TRANSPARENT")
                + event("UID:c", "DTSTART:20270111T130000Z", "DTEND:20270111T140000Z", "STATUS:CANCELLED"));
        assertThat(events).extracting(ICalendars.Event::uid, ICalendars.Event::busy, ICalendars.Event::cancelled)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("a", true, false),
                        org.assertj.core.groups.Tuple.tuple("b", false, false),
                        org.assertj.core.groups.Tuple.tuple("c", false, true));
    }

    @Test
    void timeZonesFloatingTimesAndWholeDaysBecomeInstants() {
        // Définition de fuseau volontairement fausse : c'est la base de fuseaux de Java qui fait foi.
        String zone = """
                BEGIN:VTIMEZONE\r
                TZID:Europe/Paris\r
                BEGIN:STANDARD\r
                DTSTART:19700101T000000\r
                TZOFFSETFROM:+0500\r
                TZOFFSETTO:+0500\r
                END:STANDARD\r
                END:VTIMEZONE\r
                """;
        var events = read(zone
                + event("UID:zoned", "DTSTART;TZID=Europe/Paris:20270111T100000",
                        "DTEND;TZID=Europe/Paris:20270111T110000")
                + event("UID:floating", "DTSTART:20270112T100000", "DURATION:PT45M")
                + event("UID:day", "DTSTART;VALUE=DATE:20270113"));
        assertThat(events).extracting(ICalendars.Event::uid, ICalendars.Event::start, ICalendars.Event::end)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("zoned", at("2027-01-11T09:00:00Z"),
                                at("2027-01-11T10:00:00Z")),
                        org.assertj.core.groups.Tuple.tuple("floating", at("2027-01-12T09:00:00Z"),
                                at("2027-01-12T09:45:00Z")),
                        org.assertj.core.groups.Tuple.tuple("day", at("2027-01-12T23:00:00Z"),
                                at("2027-01-13T23:00:00Z")));
    }

    @Test
    void aRepeatedEventHonoursItsExceptions() {
        var events = read(event("UID:weekly", "DTSTART;TZID=Europe/Paris:20270104T100000",
                "DTEND;TZID=Europe/Paris:20270104T110000", "RRULE:FREQ=WEEKLY;COUNT=4",
                "EXDATE;TZID=Europe/Paris:20270111T100000")
                + event("UID:weekly", "RECURRENCE-ID;TZID=Europe/Paris:20270118T100000",
                        "DTSTART;TZID=Europe/Paris:20270118T150000", "DTEND;TZID=Europe/Paris:20270118T160000"));
        assertThat(events).extracting(ICalendars.Event::start).containsExactlyInAnyOrder(
                at("2027-01-04T09:00:00Z"), at("2027-01-18T14:00:00Z"), at("2027-01-25T09:00:00Z"));
    }

    @Test
    void anInvitationIsWrittenAsTheStandardRequires() {
        String description = "Avec Yasmine, Omar ; salle 2\nمقابلة مع فريق التوظيف في المقر الرئيسي للشركة بمدينة آسفي";
        String ics = ICalendars.write(new ICalendars.Entry("entretien-1@talenthub", 2, at("2027-01-11T09:00:00Z"),
                at("2027-01-11T10:00:00Z"), "Entretien, Développeur Java", description, "Safi", null, false),
                "REQUEST", at("2027-01-01T08:00:00Z"));
        assertThat(ics.split("\r\n")).allSatisfy(
                line -> assertThat(line.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75));
        assertThat(ics).contains("METHOD:REQUEST", "SEQUENCE:2", "SUMMARY:Entretien\\, Développeur Java");
        assertThat(ics.replace("\r\n ", "")).contains("Avec Yasmine\\, Omar \\; salle 2\\nمقابلة");
        assertThat(ICalendars.read(ics, PARIS, FROM, TO)).containsExactly(new ICalendars.Event("entretien-1@talenthub",
                at("2027-01-11T09:00:00Z"), at("2027-01-11T10:00:00Z"), true, false));
    }

    @Test
    void anUnreadableDocumentIsReported() {
        assertThatThrownBy(() -> ICalendars.read("<html></html>", PARIS, FROM, TO))
                .isInstanceOf(CalDavException.class);
    }
}

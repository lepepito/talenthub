package ma.talenthub.interviews.caldav;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAmount;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.Component;
import net.fortuna.ical4j.model.Parameter;
import net.fortuna.ical4j.model.Period;
import net.fortuna.ical4j.model.Property;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.property.DateProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Lecture des événements d'un agenda (RFC 5545) et écriture des invitations. */
public final class ICalendars {

    /**
     * Un événement ou une occurrence d'un événement répété.
     *
     * @param busy      occupe la personne (ni « disponible », ni annulé)
     * @param cancelled annulé par son organisateur
     */
    public record Event(String uid, Instant start, Instant end, boolean busy, boolean cancelled) {
    }

    /** Ce qui sera écrit dans un agenda ou joint à un e-mail. */
    public record Entry(String uid, int sequence, Instant start, Instant end, String summary, String description,
            String location, String url, boolean cancelled) {
    }

    private static final Logger log = LoggerFactory.getLogger(ICalendars.class);
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private ICalendars() {
    }

    /**
     * Les événements d'un document qui touchent la période, répétitions développées.
     *
     * @param zone fuseau de la personne, pour les heures « flottantes » et les journées entières
     */
    public static List<Event> read(String ics, ZoneId zone, Instant from, Instant to) {
        Calendar calendar;
        try {
            calendar = new CalendarBuilder().build(new StringReader(ics));
        } catch (IOException | ParserException | RuntimeException e) {
            throw new CalDavException(CalDavException.Reason.INVALID_RESPONSE, "Événement illisible dans l'agenda", e);
        }
        Map<String, List<VEvent>> series = new LinkedHashMap<>();
        for (Component component : calendar.getComponents(Component.VEVENT)) {
            VEvent event = (VEvent) component;
            series.computeIfAbsent(value(event, Property.UID, ""), uid -> new ArrayList<>()).add(event);
        }
        List<Event> events = new ArrayList<>();
        series.forEach((uid, parts) -> {
            try {
                expand(uid, parts, zone, from, to, events);
            } catch (RuntimeException e) {
                // Un événement mal formé ne doit pas rendre son propriétaire impossible à planifier.
                log.warn("Événement d'agenda ignoré : {}", e.toString());
            }
        });
        return events;
    }

    private static void expand(String uid, List<VEvent> parts, ZoneId zone, Instant from, Instant to,
            List<Event> events) {
        // Les occurrences modifiées (RECURRENCE-ID) remplacent celles de la série.
        Set<Instant> replaced = new HashSet<>();
        for (VEvent part : parts) {
            date(part, Property.RECURRENCE_ID).ifPresent(id -> replaced.add(instant(id.getDate(), id, zone)));
        }
        for (VEvent part : parts) {
            var start = date(part, Property.DTSTART).orElse(null);
            if (start == null) {
                continue;
            }
            Instant first = instant(start.getDate(), start, zone);
            Duration length = length(part, start, first, zone);
            boolean cancelled = "CANCELLED".equalsIgnoreCase(value(part, Property.STATUS, ""));
            boolean busy = !cancelled && !"TRANSPARENT".equalsIgnoreCase(value(part, Property.TRANSP, ""));
            boolean recurring = part.getProperty(Property.RECURRENCE_ID).isEmpty()
                    && (part.getProperty(Property.RRULE).isPresent() || part.getProperty(Property.RDATE).isPresent());
            if (!recurring) {
                add(events, new Event(uid, first, first.plus(length), busy, cancelled), from, to);
                continue;
            }
            for (Instant occurrence : occurrences(part, start, zone, from.minus(length), to)) {
                if (!replaced.contains(occurrence)) {
                    add(events, new Event(uid, occurrence, occurrence.plus(length), busy, cancelled), from, to);
                }
            }
        }
    }

    private static void add(List<Event> events, Event event, Instant from, Instant to) {
        if (event.start().isBefore(to) && event.end().isAfter(from)) {
            events.add(event);
        }
    }

    private static List<Instant> occurrences(VEvent event, DateProperty<?> start, ZoneId zone, Instant from,
            Instant to) {
        // Une marge d'un jour : la période est comparée dans les mêmes types que DTSTART (date, heure locale…).
        ZonedDateTime begin = from.atZone(zone).minusDays(2);
        ZonedDateTime end = to.atZone(zone).plusDays(2);
        Period<? extends Temporal> window = switch (start.getDate()) {
            case LocalDate ignored -> new Period<>(begin.toLocalDate(), end.toLocalDate());
            case LocalDateTime ignored -> new Period<>(begin.toLocalDateTime(), end.toLocalDateTime());
            case OffsetDateTime ignored -> new Period<>(begin.toOffsetDateTime(), end.toOffsetDateTime());
            case Instant ignored -> new Period<>(begin.toInstant(), end.toInstant());
            default -> new Period<>(begin, end);
        };
        List<Instant> result = new ArrayList<>();
        for (Period<? extends Temporal> period : event.calculateRecurrenceSet(window)) {
            result.add(instant(period.getStart(), start, zone));
        }
        return result;
    }

    private static Duration length(VEvent event, DateProperty<?> start, Instant first, ZoneId zone) {
        var end = date(event, Property.DTEND);
        if (end.isPresent()) {
            return Duration.between(first, instant(end.get().getDate(), end.get(), zone));
        }
        var duration = event.getProperty(Property.DURATION)
                .map(p -> ((net.fortuna.ical4j.model.property.Duration) p).getDuration());
        if (duration.isPresent()) {
            TemporalAmount amount = duration.get();
            return Duration.between(first, first.atZone(zone).plus(amount).toInstant());
        }
        // Sans fin : une date couvre la journée, une heure est ponctuelle (RFC 5545).
        return start.getDate() instanceof LocalDate ? Duration.ofDays(1) : Duration.ZERO;
    }

    private static Instant instant(Temporal value, Property property, ZoneId zone) {
        return switch (value) {
            case Instant instant -> instant;
            case OffsetDateTime offset -> offset.toInstant();
            case ZonedDateTime zoned -> {
                // La base de fuseaux de Java est plus exacte que la définition jointe à l'événement
                // (le Maroc change d'heure pendant le ramadan).
                ZoneId known = zoneId(property);
                yield known == null ? zoned.toInstant() : zoned.toLocalDateTime().atZone(known).toInstant();
            }
            case LocalDateTime local -> {
                ZoneId known = zoneId(property);
                yield local.atZone(known == null ? zone : known).toInstant();
            }
            case LocalDate day -> day.atStartOfDay(zone).toInstant();
            default -> Instant.from(value);
        };
    }

    private static ZoneId zoneId(Property property) {
        return property.getParameter(Parameter.TZID).map(parameter -> {
            try {
                return ZoneId.of(((Parameter) parameter).getValue());
            } catch (DateTimeException e) {
                return null;
            }
        }).orElse(null);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static java.util.Optional<DateProperty<?>> date(VEvent event, String name) {
        return (java.util.Optional) event.getProperty(name);
    }

    private static String value(VEvent event, String name, String fallback) {
        return event.getProperty(name).map(p -> ((Property) p).getValue()).orElse(fallback);
    }

    // --- Écriture ---

    /**
     * @param method {@code null} pour un événement stocké dans un agenda (CalDAV l'interdit), sinon
     *               {@code PUBLISH} ou {@code CANCEL} pour une pièce jointe
     */
    public static String write(Entry entry, String method, Instant now) {
        List<String> lines = new ArrayList<>(List.of("BEGIN:VCALENDAR", "VERSION:2.0",
                "PRODID:-//TalentHub//Entretiens//FR", "CALSCALE:GREGORIAN"));
        if (method != null) {
            lines.add("METHOD:" + method);
        }
        lines.add("BEGIN:VEVENT");
        lines.add("UID:" + entry.uid());
        lines.add("SEQUENCE:" + entry.sequence());
        lines.add("DTSTAMP:" + UTC.format(now.truncatedTo(ChronoUnit.SECONDS)));
        lines.add("DTSTART:" + UTC.format(entry.start()));
        lines.add("DTEND:" + UTC.format(entry.end()));
        lines.add("SUMMARY:" + escape(entry.summary()));
        if (entry.description() != null) {
            lines.add("DESCRIPTION:" + escape(entry.description()));
        }
        if (entry.location() != null) {
            lines.add("LOCATION:" + escape(entry.location()));
        }
        if (entry.url() != null) {
            lines.add("URL:" + entry.url());
        }
        lines.add("STATUS:" + (entry.cancelled() ? "CANCELLED" : "CONFIRMED"));
        lines.add("TRANSP:OPAQUE");
        lines.add("END:VEVENT");
        lines.add("END:VCALENDAR");
        StringBuilder result = new StringBuilder();
        lines.forEach(line -> result.append(fold(line)).append("\r\n"));
        return result.toString();
    }

    static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n");
    }

    /** Lignes de 75 octets au plus, sans couper un caractère. */
    static String fold(String line) {
        StringBuilder result = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < line.length();) {
            int code = line.codePointAt(i);
            String character = Character.toString(code);
            int size = character.getBytes(StandardCharsets.UTF_8).length;
            if (bytes + size > 75) {
                result.append("\r\n ");
                bytes = 1;
            }
            result.append(character);
            bytes += size;
            i += Character.charCount(code);
        }
        return result.toString();
    }
}

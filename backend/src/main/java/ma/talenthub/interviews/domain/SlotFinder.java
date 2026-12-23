package ma.talenthub.interviews.domain;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Créneaux où tous les intervenants obligatoires sont libres pendant leurs heures de travail (D1).
 * Calcul pur : les agendas sont lus avant.
 */
final class SlotFinder {

    static final Duration STEP = Duration.ofMinutes(30);

    record Person(WorkHours hours, List<Interval> busy, boolean mandatory) {

        boolean free(Instant from, Instant to) {
            return hours.covers(from, to) && busy.stream().noneMatch(b -> b.overlaps(from, to));
        }
    }

    /** @param optionalFree nombre d'intervenants facultatifs libres aussi */
    record Slot(Instant start, Instant end, int optionalFree) {
    }

    private SlotFinder() {
    }

    static List<Slot> free(List<Person> people, Duration duration, Instant from, Instant to) {
        List<Person> mandatory = people.stream().filter(Person::mandatory).toList();
        List<Person> optional = people.stream().filter(p -> !p.mandatory()).toList();
        List<Slot> slots = new ArrayList<>();
        if (mandatory.isEmpty()) {
            return slots;
        }
        // Départs à l'heure ou à la demie.
        Instant start = from.truncatedTo(ChronoUnit.HOURS);
        while (start.isBefore(from)) {
            start = start.plus(STEP);
        }
        for (; !start.plus(duration).isAfter(to); start = start.plus(STEP)) {
            Instant begin = start;
            Instant end = start.plus(duration);
            if (mandatory.stream().allMatch(p -> p.free(begin, end))) {
                slots.add(new Slot(begin, end, (int) optional.stream().filter(p -> p.free(begin, end)).count()));
            }
        }
        return slots;
    }

    /**
     * Quelques propositions réparties sur plusieurs jours, plutôt que toutes à la suite : d'abord les
     * mieux suivies par les intervenants facultatifs, puis proches de 10 h ou 15 h.
     */
    static List<Slot> spread(List<Slot> free, int count, ZoneId zone) {
        Map<LocalDate, List<Slot>> byDay = new LinkedHashMap<>();
        free.stream().sorted(Comparator.comparing(Slot::start))
                .forEach(s -> byDay.computeIfAbsent(s.start().atZone(zone).toLocalDate(), d -> new ArrayList<>())
                        .add(s));
        Comparator<Slot> preference = Comparator.<Slot>comparingInt(s -> -s.optionalFree())
                .thenComparingLong(s -> distance(s.start().atZone(zone).toLocalTime()))
                .thenComparing(Slot::start);
        byDay.values().forEach(day -> day.sort(preference));
        List<Slot> chosen = new ArrayList<>();
        // Un par jour d'abord, puis un second par jour à au moins deux heures du premier.
        for (int round = 0; round < 4 && chosen.size() < count; round++) {
            for (List<Slot> day : byDay.values()) {
                if (chosen.size() >= count) {
                    break;
                }
                day.stream()
                        .filter(s -> chosen.stream().noneMatch(c -> Math.abs(Duration.between(c.start(), s.start())
                                .toMinutes()) < 120))
                        .findFirst()
                        .ifPresent(chosen::add);
            }
        }
        chosen.sort(Comparator.comparing(Slot::start));
        return chosen;
    }

    private static long distance(LocalTime time) {
        long morning = Math.abs(Duration.between(LocalTime.of(10, 0), time).toMinutes());
        long afternoon = Math.abs(Duration.between(LocalTime.of(15, 0), time).toMinutes());
        return Math.min(morning, afternoon);
    }
}

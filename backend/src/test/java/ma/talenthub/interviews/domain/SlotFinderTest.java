package ma.talenthub.interviews.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;

class SlotFinderTest {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final Duration HOUR = Duration.ofHours(1);

    /** Le 11 janvier 2027 est un lundi. */
    private static Instant at(String local) {
        return LocalDateTime.parse(local).atZone(CASABLANCA).toInstant();
    }

    private static Interval busy(String from, String to) {
        return new Interval(at(from), at(to));
    }

    private static SlotFinder.Person person(boolean mandatory, Interval... busy) {
        return new SlotFinder.Person(WorkHours.defaults(CASABLANCA), List.of(busy), mandatory);
    }

    private static List<String> starts(List<SlotFinder.Slot> slots) {
        return slots.stream().map(s -> s.start().atZone(CASABLANCA).toLocalDateTime().toString()).toList();
    }

    @Test
    void slotsStayInWorkingHoursOutsideTheBreakAndTheBusyTimes() {
        var free = SlotFinder.free(List.of(person(true, busy("2027-01-11T10:00", "2027-01-11T11:00"))), HOUR,
                at("2027-01-11T00:00"), at("2027-01-12T00:00"));
        assertThat(starts(free)).containsExactly("2027-01-11T09:00", "2027-01-11T11:00", "2027-01-11T11:30",
                "2027-01-11T12:00", "2027-01-11T14:00", "2027-01-11T14:30", "2027-01-11T15:00", "2027-01-11T15:30",
                "2027-01-11T16:00", "2027-01-11T16:30", "2027-01-11T17:00");
    }

    @Test
    void everyMandatoryPersonMustBeFreeAndOptionalOnesAreCounted() {
        var dubai = new SlotFinder.Person(WorkHours.defaults(ZoneId.of("Asia/Dubai")), List.of(), true);
        var free = SlotFinder.free(List.of(person(true), dubai,
                person(false, busy("2027-01-11T09:00", "2027-01-11T12:00"))), HOUR,
                at("2027-01-11T00:00"), at("2027-01-12T00:00"));
        // À Dubaï, 9 h-18 h avec une pause à 13 h, vus de Casablanca, bornent la journée commune.
        assertThat(free).isNotEmpty().allSatisfy(s -> {
            var local = s.start().atZone(ZoneId.of("Asia/Dubai")).toLocalTime();
            assertThat(local).isBetween(java.time.LocalTime.of(9, 0), java.time.LocalTime.of(17, 0));
            assertThat(s.start()).isAfterOrEqualTo(at("2027-01-11T09:00"));
        });
        assertThat(free.getFirst().optionalFree()).isZero();
        assertThat(free.getLast().optionalFree()).isEqualTo(1);
    }

    @Test
    void thereIsNoSlotOnADayOffAndStartsAreOnTheHalfHour() {
        assertThat(SlotFinder.free(List.of(person(true)), HOUR, at("2027-01-16T00:00"), at("2027-01-18T00:00")))
                .isEmpty();
        var free = SlotFinder.free(List.of(person(true)), HOUR, at("2027-01-11T09:10"), at("2027-01-11T11:00"));
        assertThat(starts(free)).containsExactly("2027-01-11T09:30", "2027-01-11T10:00");
    }

    @Test
    void proposalsAreSpreadOverSeveralDays() {
        var free = SlotFinder.free(List.of(person(true)), HOUR, at("2027-01-11T00:00"), at("2027-01-14T00:00"));
        var chosen = SlotFinder.spread(free, 5, CASABLANCA);
        assertThat(starts(chosen)).containsExactly("2027-01-11T10:00", "2027-01-11T15:00", "2027-01-12T10:00",
                "2027-01-12T15:00", "2027-01-13T10:00");
    }
}

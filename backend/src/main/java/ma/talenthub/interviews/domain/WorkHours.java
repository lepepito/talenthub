package ma.talenthub.interviews.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.EnumSet;
import java.util.Set;

/** Plages de travail d'une personne, dans son fuseau. */
record WorkHours(ZoneId zone, Set<DayOfWeek> days, LocalTime start, LocalTime end, LocalTime breakStart,
        LocalTime breakEnd) {

    static WorkHours defaults(ZoneId zone) {
        return new WorkHours(zone, EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), LocalTime.of(9, 0),
                LocalTime.of(18, 0), LocalTime.of(13, 0), LocalTime.of(14, 0));
    }

    /** La période tient entière dans une journée de travail, hors pause. */
    boolean covers(Instant from, Instant to) {
        ZonedDateTime first = from.atZone(zone);
        ZonedDateTime last = to.atZone(zone);
        LocalDate day = first.toLocalDate();
        if (!days.contains(day.getDayOfWeek()) || !last.toLocalDate().equals(day)) {
            return false;
        }
        LocalTime begin = first.toLocalTime();
        LocalTime finish = last.toLocalTime();
        if (begin.isBefore(start) || finish.isAfter(end)) {
            return false;
        }
        return breakStart == null || !finish.isAfter(breakStart) || !begin.isBefore(breakEnd);
    }

    static int mask(Set<DayOfWeek> days) {
        return days.stream().mapToInt(d -> 1 << (d.getValue() - 1)).sum();
    }

    static Set<DayOfWeek> days(int mask) {
        Set<DayOfWeek> result = EnumSet.noneOf(DayOfWeek.class);
        for (DayOfWeek day : DayOfWeek.values()) {
            if ((mask & (1 << (day.getValue() - 1))) != 0) {
                result.add(day);
            }
        }
        return result;
    }
}

package ma.talenthub.interviews.domain;

import java.time.Instant;

record Interval(Instant start, Instant end) {

    boolean overlaps(Instant from, Instant to) {
        return start.isBefore(to) && from.isBefore(end);
    }

    String text() {
        return start + "/" + end;
    }

    static Interval parse(String text) {
        int slash = text.indexOf('/');
        return new Interval(Instant.parse(text.substring(0, slash)), Instant.parse(text.substring(slash + 1)));
    }
}

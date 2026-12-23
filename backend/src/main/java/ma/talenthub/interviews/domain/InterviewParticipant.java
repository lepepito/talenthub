package ma.talenthub.interviews.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Un intervenant et l'événement de son agenda. */
@Entity
@Table(name = "interview_participant")
class InterviewParticipant extends TenantOwnedEntity {

    private UUID interviewId;
    private UUID userId;
    private boolean mandatory;
    @Enumerated(EnumType.STRING)
    private CalendarState calendarState = CalendarState.NONE;
    private String eventUrl;
    private String eventEtag;
    private Instant observedStart;
    private Instant observedEnd;
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> conflicts = new ArrayList<>();
    @JdbcTypeCode(SqlTypes.JSON)
    private List<String> ignoredConflicts = new ArrayList<>();
    private Instant bookedFrom;
    private Instant bookedTo;

    protected InterviewParticipant() {
    }

    InterviewParticipant(UUID interviewId, UUID userId, boolean mandatory) {
        this.interviewId = interviewId;
        this.userId = userId;
        this.mandatory = mandatory;
    }

    /** Réserve l'intervenant sur l'entretien (seuls les obligatoires le sont). */
    void book(Instant from, Instant to) {
        this.bookedFrom = mandatory ? from : null;
        this.bookedTo = mandatory ? to : null;
    }

    void release() {
        this.bookedFrom = null;
        this.bookedTo = null;
    }

    void toWrite() {
        this.calendarState = CalendarState.PENDING;
        this.observedStart = null;
        this.observedEnd = null;
        this.conflicts = new ArrayList<>();
        this.ignoredConflicts = new ArrayList<>();
    }

    void written(String url, String etag) {
        this.calendarState = CalendarState.OK;
        this.eventUrl = url;
        this.eventEtag = etag;
    }

    void state(CalendarState state) {
        this.calendarState = state;
        if (state != CalendarState.MOVED) {
            this.observedStart = null;
            this.observedEnd = null;
        }
        if (state != CalendarState.CONFLICT) {
            this.conflicts = new ArrayList<>();
        }
    }

    void seen(String etag) {
        this.eventEtag = etag;
    }

    void moved(Instant start, Instant end) {
        state(CalendarState.MOVED);
        this.observedStart = start;
        this.observedEnd = end;
    }

    void conflicting(List<Interval> intervals) {
        this.conflicts = intervals.stream().map(Interval::text).toList();
        this.calendarState = CalendarState.CONFLICT;
        this.observedStart = null;
        this.observedEnd = null;
    }

    /** Le recruteur garde l'horaire malgré ces chevauchements. */
    void ignoreConflicts() {
        List<String> ignored = new ArrayList<>(ignoredConflicts);
        ignored.addAll(conflicts);
        this.ignoredConflicts = ignored;
        state(CalendarState.OK);
    }

    void forget() {
        this.eventUrl = null;
        this.eventEtag = null;
    }

    UUID interviewId() {
        return interviewId;
    }

    UUID userId() {
        return userId;
    }

    boolean mandatory() {
        return mandatory;
    }

    CalendarState calendarState() {
        return calendarState;
    }

    String eventUrl() {
        return eventUrl;
    }

    String eventEtag() {
        return eventEtag;
    }

    Instant observedStart() {
        return observedStart;
    }

    Instant observedEnd() {
        return observedEnd;
    }

    List<Interval> conflicts() {
        return conflicts.stream().map(Interval::parse).toList();
    }

    Instant bookedFrom() {
        return bookedFrom;
    }

    Instant bookedTo() {
        return bookedTo;
    }

    boolean ignores(Interval interval) {
        return ignoredConflicts.contains(interval.text());
    }
}

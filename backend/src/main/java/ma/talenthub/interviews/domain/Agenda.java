package ma.talenthub.interviews.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;
import ma.talenthub.interviews.AgendaStatus;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Disponibilités d'un membre de l'équipe, et son agenda externe s'il l'a relié. */
@Entity
@Table(name = "agenda")
class Agenda extends TenantOwnedEntity {

    private UUID userId;
    private String timeZone;
    private int workDays;
    private LocalTime dayStart;
    private LocalTime dayEnd;
    private LocalTime breakStart;
    private LocalTime breakEnd;
    private String calendarUrl;
    private String calendarName;
    private String username;
    private byte[] secret;
    @Enumerated(EnumType.STRING)
    private AgendaStatus status = AgendaStatus.NOT_CONNECTED;
    private Instant lastSyncAt;
    private String lastError;

    protected Agenda() {
    }

    Agenda(UUID userId, WorkHours defaults) {
        this.userId = userId;
        hours(defaults);
    }

    void hours(WorkHours hours) {
        this.timeZone = hours.zone().getId();
        this.workDays = WorkHours.mask(hours.days());
        this.dayStart = hours.start();
        this.dayEnd = hours.end();
        this.breakStart = hours.breakStart();
        this.breakEnd = hours.breakEnd();
    }

    WorkHours hours() {
        return new WorkHours(ZoneId.of(timeZone), WorkHours.days(workDays), dayStart, dayEnd, breakStart, breakEnd);
    }

    void connect(String url, String name, String username, byte[] secret) {
        this.calendarUrl = url;
        this.calendarName = name;
        this.username = username;
        this.secret = secret;
        this.status = AgendaStatus.CONNECTED;
        this.lastError = null;
    }

    void disconnect() {
        this.calendarUrl = null;
        this.calendarName = null;
        this.username = null;
        this.secret = null;
        this.status = AgendaStatus.NOT_CONNECTED;
        this.lastSyncAt = null;
        this.lastError = null;
    }

    void synced(Instant at) {
        this.status = AgendaStatus.CONNECTED;
        this.lastSyncAt = at;
        this.lastError = null;
    }

    void failed(String error) {
        this.status = AgendaStatus.ERROR;
        this.lastError = error.length() > 500 ? error.substring(0, 500) : error;
    }

    boolean connected() {
        return calendarUrl != null;
    }

    UUID userId() {
        return userId;
    }

    String calendarUrl() {
        return calendarUrl;
    }

    String calendarName() {
        return calendarName;
    }

    String username() {
        return username;
    }

    byte[] secret() {
        return secret;
    }

    AgendaStatus status() {
        return status;
    }

    Instant lastSyncAt() {
        return lastSyncAt;
    }

    String lastError() {
        return lastError;
    }
}

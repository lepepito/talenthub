package ma.talenthub.interviews.domain;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.identity.CompanyDirectory;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.interviews.AgendaStatus;
import ma.talenthub.interviews.CalendarState;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.caldav.CalDavException;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.crypto.SecretBox;
import ma.talenthub.shared.jobs.JobQueue;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Disponibilités et agenda externe de chacun. Les appels au serveur d'agenda se font hors
 * transaction : une réponse lente ne retient pas de connexion à la base.
 */
@Service
public class AgendaService {

    public record Hours(String timeZone, Set<DayOfWeek> days, LocalTime start, LocalTime end, LocalTime breakStart,
            LocalTime breakEnd) {
    }

    public record Calendar(String url, String name, String username, AgendaStatus status, Instant lastSyncAt,
            String lastError) {
    }

    /** @param calendar {@code null} sans agenda relié */
    public record View(Hours hours, Calendar calendar) {
    }

    public record Member(UUID userId, String name, String role, AgendaStatus status) {
    }

    private final AgendaRepository agendas;
    private final CompanyDirectory companies;
    private final UserDirectory users;
    private final CalDavClient caldav;
    private final SecretBox secrets;
    private final AuditTrail audit;
    private final InterviewParticipantRepository participants;
    private final JobQueue jobs;
    private final Clock clock;
    private final TransactionTemplate transaction;

    AgendaService(AgendaRepository agendas, CompanyDirectory companies, UserDirectory users, CalDavClient caldav,
            SecretBox secrets, AuditTrail audit, InterviewParticipantRepository participants, JobQueue jobs,
            Clock clock, PlatformTransactionManager transactionManager) {
        this.participants = participants;
        this.jobs = jobs;
        this.clock = clock;
        this.agendas = agendas;
        this.companies = companies;
        this.users = users;
        this.caldav = caldav;
        this.secrets = secrets;
        this.audit = audit;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    public View view(CurrentUser user) {
        return transaction.execute(status -> view(agendas.findByUserId(user.userId())
                .orElseGet(() -> new Agenda(user.userId(), defaults()))));
    }

    public View saveHours(CurrentUser user, Hours hours) {
        ZoneId zone = zone(hours.timeZone());
        if (hours.days() == null || hours.days().isEmpty()) {
            throw ApiException.badRequest("agenda.no_day", "Choisissez au moins un jour de travail");
        }
        if (hours.start() == null || hours.end() == null || !hours.start().isBefore(hours.end())) {
            throw ApiException.badRequest("agenda.hours", "La journée doit commencer avant de finir");
        }
        boolean pause = hours.breakStart() != null || hours.breakEnd() != null;
        if (pause && (hours.breakStart() == null || hours.breakEnd() == null
                || !hours.breakStart().isBefore(hours.breakEnd()))) {
            throw ApiException.badRequest("agenda.break", "La pause doit commencer avant de finir");
        }
        return transaction.execute(status -> {
            Agenda agenda = mine(user.userId());
            agenda.hours(new WorkHours(zone, hours.days(), hours.start(), hours.end(), hours.breakStart(),
                    hours.breakEnd()));
            return view(agendas.save(agenda));
        });
    }

    /** Les agendas du compte, à partir de l'adresse du serveur ou de celle d'un agenda. */
    public List<CalDavClient.CalendarInfo> discover(String address, String username, String password) {
        return caldav(() -> caldav.discover(address, new CalDavClient.Credentials(username, password)));
    }

    public View connect(CurrentUser user, String calendarUrl, String username, String password) {
        CalDavClient.CalendarInfo calendar = caldav(
                () -> caldav.describe(calendarUrl, new CalDavClient.Credentials(username, password)));
        return transaction.execute(status -> {
            Agenda agenda = mine(user.userId());
            agenda.connect(calendar.url(), calendar.name(), username,
                    secrets.seal(password, secretContext(user.userId())));
            agendas.save(agenda);
            audit.record("agenda.connected", "user", user.userId());
            // Les entretiens déjà prévus apparaissent dans l'agenda qui vient d'être relié.
            participants.findUpcoming(user.userId(), clock.instant()).forEach(participant -> {
                participant.forget();
                participant.toWrite();
                jobs.enqueue(CalendarPublishJob.TYPE,
                        Map.of("interviewId", participant.interviewId().toString()));
            });
            return view(agenda);
        });
    }

    public void disconnect(CurrentUser user) {
        transaction.executeWithoutResult(status -> agendas.findByUserId(user.userId()).ifPresent(agenda -> {
            agenda.disconnect();
            participants.findUpcoming(user.userId(), clock.instant()).forEach(participant -> {
                participant.forget();
                participant.state(CalendarState.NONE);
            });
            audit.record("agenda.disconnected", "user", user.userId());
        }));
    }

    /** L'équipe et la connexion de leurs agendas, pour choisir les intervenants. */
    public List<Member> team() {
        return transaction.execute(status -> {
            var active = users.activeUsers();
            Map<UUID, Agenda> byUser = byUser(active.stream().map(u -> u.id()).toList());
            return active.stream().map(u -> new Member(u.id(), u.fullName(), u.role().name(),
                    byUser.containsKey(u.id()) ? byUser.get(u.id()).status() : AgendaStatus.NOT_CONNECTED)).toList();
        });
    }

    // --- Pour les autres services du module (dans une transaction) ---

    Map<UUID, Agenda> byUser(Collection<UUID> userIds) {
        return agendas.findByUserIdIn(userIds).stream().collect(Collectors.toMap(Agenda::userId, Function.identity()));
    }

    WorkHours defaults() {
        return WorkHours.defaults(ZoneId.of(companies.get(TenantContext.require()).timezone()));
    }

    CalDavClient.Credentials credentials(Agenda agenda) {
        return new CalDavClient.Credentials(agenda.username(),
                secrets.open(agenda.secret(), secretContext(agenda.userId())));
    }

    private String secretContext(UUID userId) {
        return "agenda:" + TenantContext.require() + ":" + userId;
    }

    private Agenda mine(UUID userId) {
        return agendas.findByUserId(userId).orElseGet(() -> new Agenda(userId, defaults()));
    }

    private static View view(Agenda agenda) {
        WorkHours hours = agenda.hours();
        Calendar calendar = agenda.connected()
                ? new Calendar(agenda.calendarUrl(), agenda.calendarName(), agenda.username(), agenda.status(),
                        agenda.lastSyncAt(), agenda.lastError())
                : null;
        return new View(new Hours(hours.zone().getId(), hours.days(), hours.start(), hours.end(), hours.breakStart(),
                hours.breakEnd()), calendar);
    }

    static ZoneId zone(String id) {
        try {
            if (id == null || !ZoneId.getAvailableZoneIds().contains(id)) {
                throw new IllegalArgumentException(id);
            }
            return ZoneId.of(id);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("agenda.time_zone", "Fuseau horaire inconnu");
        }
    }

    /** Les erreurs du serveur d'agenda deviennent des messages que l'utilisateur peut corriger. */
    private static <T> T caldav(java.util.function.Supplier<T> call) {
        try {
            return call.get();
        } catch (CalDavException e) {
            throw ApiException.badRequest("agenda." + e.reason().name().toLowerCase(java.util.Locale.ROOT),
                    e.getMessage());
        }
    }
}

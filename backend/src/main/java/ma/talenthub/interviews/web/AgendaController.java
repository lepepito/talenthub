package ma.talenthub.interviews.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import ma.talenthub.interviews.caldav.CalDavClient;
import ma.talenthub.interviews.domain.AgendaService;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Disponibilités et agenda externe de l'utilisateur connecté. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Agendas")
class AgendaController {

    record HoursRequest(@NotBlank String timeZone, @NotNull Set<DayOfWeek> days, @NotNull LocalTime start,
            @NotNull LocalTime end, LocalTime breakStart, LocalTime breakEnd) {
    }

    record DiscoverRequest(@NotBlank @Size(max = 500) String address, @NotBlank @Size(max = 200) String username,
            @NotBlank @Size(max = 200) String password) {
    }

    record ConnectRequest(@NotBlank @Size(max = 700) String url, @NotBlank @Size(max = 200) String username,
            @NotBlank @Size(max = 200) String password) {
    }

    private final AgendaService agendas;
    private final RateLimiter limiter;

    AgendaController(AgendaService agendas, RateLimiter limiter) {
        this.agendas = agendas;
        this.limiter = limiter;
    }

    @GetMapping("/me/agenda")
    AgendaService.View view(CurrentUser user) {
        return agendas.view(user);
    }

    @PutMapping("/me/agenda/hours")
    AgendaService.View hours(@Valid @RequestBody HoursRequest request, CurrentUser user) {
        return agendas.saveHours(user, new AgendaService.Hours(request.timeZone(), request.days(), request.start(),
                request.end(), request.breakStart(), request.breakEnd()));
    }

    /** Les agendas proposés par le serveur, pour que la personne choisisse le sien. */
    @PostMapping("/me/agenda/discover")
    List<CalDavClient.CalendarInfo> discover(@Valid @RequestBody DiscoverRequest request, CurrentUser user) {
        // Le serveur contacte l'adresse saisie : quelques essais par minute suffisent.
        limiter.require("caldav:" + user.userId(), 10, java.time.Duration.ofMinutes(1));
        return agendas.discover(request.address(), request.username(), request.password());
    }

    @PutMapping("/me/agenda/calendar")
    AgendaService.View connect(@Valid @RequestBody ConnectRequest request, CurrentUser user) {
        limiter.require("caldav:" + user.userId(), 10, java.time.Duration.ofMinutes(1));
        return agendas.connect(user, request.url(), request.username(), request.password());
    }

    @DeleteMapping("/me/agenda/calendar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void disconnect(CurrentUser user) {
        agendas.disconnect(user);
    }

    @GetMapping("/interviewers")
    @PreAuthorize("hasAnyRole('COMPANY_ADMIN', 'RECRUITER')")
    List<AgendaService.Member> team() {
        return agendas.team();
    }
}

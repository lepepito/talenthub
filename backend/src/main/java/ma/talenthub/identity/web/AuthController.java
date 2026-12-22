package ma.talenthub.identity.web;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import ma.talenthub.identity.CompanyType;
import ma.talenthub.identity.domain.AuthService;
import ma.talenthub.identity.domain.RegistrationService;
import ma.talenthub.identity.domain.SecurityProperties;
import ma.talenthub.shared.web.ApiException;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("api")
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentification")
@SecurityRequirements
class AuthController {

    static final String REFRESH_COOKIE = "th_refresh";
    private static final String CSRF_HEADER = "X-Requested-With";

    record RegisterRequest(@NotBlank @Size(max = 120) String companyName, @NotNull CompanyType companyType,
            @NotBlank @Size(max = 120) String fullName, @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(min = 10, max = 72) String password, @Pattern(regexp = "fr|ar|en") String locale,
            @Size(max = 60) String timezone) {
    }

    record LoginRequest(@NotBlank @Size(max = 254) String email, @NotBlank @Size(max = 200) String password) {
    }

    private final AuthService auth;
    private final RegistrationService registration;
    private final SecurityProperties properties;
    private final Clock clock;

    AuthController(AuthService auth, RegistrationService registration, SecurityProperties properties, Clock clock) {
        this.auth = auth;
        this.registration = registration;
        this.properties = properties;
        this.clock = clock;
    }

    /** Inscription d'une entreprise et de son premier administrateur. */
    @PostMapping("/register")
    ResponseEntity<SessionResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        var session = registration.register(new RegistrationService.RegisterCommand(request.companyName(),
                request.companyType(), request.fullName(), request.email(), request.password(),
                request.locale() == null ? "fr" : request.locale(), validZone(request.timezone())),
                http.getRemoteAddr());
        return respond(HttpStatus.CREATED, session);
    }

    @PostMapping("/login")
    ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return respond(HttpStatus.OK, auth.login(request.email(), request.password(), http.getRemoteAddr()));
    }

    @PostMapping("/refresh")
    ResponseEntity<SessionResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
            @RequestHeader(name = CSRF_HEADER, required = false) String requestedWith) {
        requireClientHeader(requestedWith);
        if (token == null) {
            throw ApiException.unauthorized("auth.session_expired", "Session expirée, reconnectez-vous");
        }
        return respond(HttpStatus.OK, auth.refresh(token));
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String token,
            @RequestHeader(name = CSRF_HEADER, required = false) String requestedWith) {
        requireClientHeader(requestedWith);
        if (token != null) {
            auth.logout(token);
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<SessionResponse> respond(HttpStatus status, AuthService.Session session) {
        Duration maxAge = Duration.between(clock.instant(), session.refreshExpiresAt());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), maxAge).toString())
                .body(SessionResponse.of(session));
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(properties.secureCookies())
                .sameSite("Strict")
                .path("/api/v1/auth")
                .maxAge(maxAge)
                .build();
    }

    /** Défense CSRF en plus de SameSite : un formulaire tiers ne peut pas ajouter cet en-tête. */
    private static void requireClientHeader(String requestedWith) {
        if (!"talenthub".equals(requestedWith)) {
            throw ApiException.forbidden("auth.csrf", "En-tête X-Requested-With manquant");
        }
    }

    private static String validZone(String timezone) {
        if (timezone != null && ZoneId.getAvailableZoneIds().contains(timezone)) {
            return timezone;
        }
        return "Africa/Casablanca";
    }
}

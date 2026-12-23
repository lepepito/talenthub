package ma.talenthub.identity.infra;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ma.talenthub.identity.IntegrationClient;
import ma.talenthub.identity.domain.ApiKeyService;
import ma.talenthub.shared.ratelimit.RateLimitExceededException;
import ma.talenthub.shared.ratelimit.RateLimiter;
import ma.talenthub.shared.tenant.TenantContext;
import ma.talenthub.shared.tenant.TenantScope;
import ma.talenthub.shared.web.ProblemWriter;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Authentifie un partenaire par sa clé ({@code Authorization: Bearer th_…}) et pose son entreprise. */
class IntegrationAuthFilter extends OncePerRequestFilter {

    private static final int PER_MINUTE = 120;

    private final ApiKeyService keys;
    private final TenantScope tenantScope;
    private final RateLimiter limiter;
    private final ProblemWriter problems;

    IntegrationAuthFilter(ApiKeyService keys, TenantScope tenantScope, RateLimiter limiter, ProblemWriter problems) {
        this.keys = keys;
        this.tenantScope = tenantScope;
        this.limiter = limiter;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            // Avant toute recherche en base : des clés inventées en masse ne la sollicitent pas.
            limiter.require("integration:ip:" + request.getRemoteAddr(), PER_MINUTE * 2, Duration.ofMinutes(1));
            Optional<IntegrationClient> client = authenticate(request.getHeader("Authorization"));
            if (client.isEmpty()) {
                problems.write(response, HttpStatus.UNAUTHORIZED, "integration.invalid_key",
                        "Clé d'API absente, inconnue ou révoquée");
                return;
            }
            limiter.require("integration:key:" + client.get().keyId(), PER_MINUTE, Duration.ofMinutes(1));
            proceed(client.get(), request, response, chain);
        } catch (RateLimitExceededException e) {
            response.setHeader("Retry-After", Long.toString(e.retryAfterSeconds()));
            problems.write(response, HttpStatus.TOO_MANY_REQUESTS, e.code(), e.getMessage());
        }
    }

    private Optional<IntegrationClient> authenticate(String header) {
        if (header == null || !header.startsWith("Bearer ")) {
            return Optional.empty();
        }
        String secret = header.substring(7).strip();
        Optional<UUID> tenant = ApiKeyService.tenantOf(secret);
        return tenant.flatMap(id -> tenantScope.execute(id, () -> keys.authenticate(secret)));
    }

    private static void proceed(IntegrationClient client, HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws ServletException, IOException {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(client, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + IntegrationClient.ROLE))));
        SecurityContextHolder.setContext(context);
        try {
            TenantContext.call(client.tenantId(), () -> {
                chain.doFilter(request, response);
                return null;
            });
        } catch (IOException | ServletException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException(e);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}

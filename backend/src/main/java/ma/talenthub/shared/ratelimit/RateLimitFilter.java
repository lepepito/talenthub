package ma.talenthub.shared.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ProblemWriter;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limite globale de l'API : par utilisateur connecté, sinon par adresse IP. */
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimiter limiter;
    private final RateLimitProperties properties;
    private final ProblemWriter problems;

    public RateLimitFilter(RateLimiter limiter, RateLimitProperties properties, ProblemWriter problems) {
        this.limiter = limiter;
        this.properties = properties;
        this.problems = problems;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var user = CurrentUser.fromContext();
        try {
            if (user.isPresent()) {
                limiter.require("api:user:" + user.get().userId(), properties.userPerMinute(), Duration.ofMinutes(1));
            } else {
                limiter.require("api:ip:" + request.getRemoteAddr(), properties.anonymousPerMinute(), Duration.ofMinutes(1));
            }
        } catch (RateLimitExceededException e) {
            response.setHeader("Retry-After", Long.toString(e.retryAfterSeconds()));
            problems.write(response, HttpStatus.TOO_MANY_REQUESTS, e.code(), e.getMessage());
            return;
        }
        chain.doFilter(request, response);
    }
}

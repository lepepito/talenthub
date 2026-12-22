package ma.talenthub.shared.ratelimit;

import java.time.Duration;
import ma.talenthub.shared.web.ApiException;
import org.springframework.http.HttpStatus;

public class RateLimitExceededException extends ApiException {

    private final Duration retryAfter;

    public RateLimitExceededException(Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, "rate_limit.exceeded", "Trop de requêtes, réessayez dans un instant");
        this.retryAfter = retryAfter;
    }

    public long retryAfterSeconds() {
        return Math.max(1, retryAfter.toSeconds());
    }
}

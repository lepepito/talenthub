package ma.talenthub.shared.jobs;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("talenthub.jobs")
public record JobProperties(int workers, Duration sweepInterval) {
}

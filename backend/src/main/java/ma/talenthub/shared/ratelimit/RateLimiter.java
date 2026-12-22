package ma.talenthub.shared.ratelimit;

import io.github.bucket4j.BucketConfiguration;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.distributed.ExpirationAfterWriteStrategy;
import io.github.bucket4j.distributed.proxy.ProxyManager;
import io.github.bucket4j.redis.lettuce.Bucket4jLettuce;
import io.lettuce.core.RedisClient;
import io.lettuce.core.codec.ByteArrayCodec;
import io.lettuce.core.codec.RedisCodec;
import io.lettuce.core.codec.StringCodec;
import java.time.Duration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.stereotype.Component;

/**
 * Limitation de débit partagée entre toutes les instances, avec des « seaux à jetons » stockés
 * dans Redis. Protège l'API et freine le bourrage d'identifiants sur la connexion.
 */
@Component
public class RateLimiter {

    private final LettuceConnectionFactory connectionFactory;
    private final RateLimitProperties properties;
    private volatile ProxyManager<String> buckets;

    RateLimiter(LettuceConnectionFactory connectionFactory, RateLimitProperties properties) {
        this.connectionFactory = connectionFactory;
        this.properties = properties;
    }

    /** Consomme un jeton ; lève une erreur 429 si le seau est vide. */
    public void require(String key, int capacity, Duration period) {
        if (!properties.enabled()) {
            return;
        }
        ConsumptionProbe probe = buckets()
                .getProxy("rl:" + key, () -> BucketConfiguration.builder()
                        .addLimit(limit -> limit.capacity(capacity).refillGreedy(capacity, period))
                        .build())
                .tryConsumeAndReturnRemaining(1);
        if (!probe.isConsumed()) {
            throw new RateLimitExceededException(Duration.ofNanos(probe.getNanosToWaitForRefill()));
        }
    }

    private ProxyManager<String> buckets() {
        ProxyManager<String> current = buckets;
        if (current == null) {
            synchronized (this) {
                current = buckets;
                if (current == null) {
                    RedisClient client = (RedisClient) connectionFactory.getRequiredNativeClient();
                    current = Bucket4jLettuce
                            .casBasedBuilder(client.connect(RedisCodec.of(StringCodec.UTF8, ByteArrayCodec.INSTANCE)))
                            .expirationAfterWrite(ExpirationAfterWriteStrategy
                                    .basedOnTimeForRefillingBucketUpToMax(Duration.ofMinutes(1)))
                            .build();
                    buckets = current;
                }
            }
        }
        return current;
    }
}

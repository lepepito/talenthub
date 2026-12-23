package ma.talenthub.shared.jobs;

import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.redis.spring.RedisLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Les traitements planifiés (balayage des tâches, clôture des offres, purges) tournent sur le worker.
 * Avec plusieurs workers, un verrou dans Redis réserve chaque traitement à un seul d'entre eux.
 */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT30M")
class SchedulingConfig {

    @Bean
    LockProvider lockProvider(RedisConnectionFactory redis) {
        return new RedisLockProvider(redis, "talenthub");
    }
}

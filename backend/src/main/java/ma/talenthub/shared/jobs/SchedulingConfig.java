package ma.talenthub.shared.jobs;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Les traitements planifiés (balayage des tâches, clôture des offres, purges) tournent sur le worker. */
@Configuration(proxyBeanMethods = false)
@Profile("worker")
@EnableScheduling
class SchedulingConfig {
}

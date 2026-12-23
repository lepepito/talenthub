package ma.talenthub.shared.jobs;

import io.lettuce.core.KeyValue;
import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.talenthub.shared.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exécute les tâches de fond. Plusieurs instances du worker peuvent tourner : une tâche est
 * « prise » par une seule mise à jour atomique, et reprise si son exécutant disparaît.
 */
@Component
@Profile("worker")
class JobWorker implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(JobWorker.class);
    private static final Duration LEASE = Duration.ofMinutes(5);

    private record Claimed(UUID id, UUID tenantId, String type, String payload, int attempts) {
    }

    private final JdbcClient jdbc;
    private final LettuceConnectionFactory redisFactory;
    private final JobQueue queue;
    private final JsonMapper json;
    private final Clock clock;
    private final Map<String, JobHandler> handlers;
    private final int workers;
    private volatile boolean running;
    private ExecutorService executor;

    JobWorker(JdbcClient jdbc, LettuceConnectionFactory redisFactory, JobQueue queue, JsonMapper json, Clock clock,
            List<JobHandler> handlers, JobProperties properties) {
        this.jdbc = jdbc;
        this.redisFactory = redisFactory;
        this.queue = queue;
        this.json = json;
        this.clock = clock;
        this.handlers = handlers.stream().collect(Collectors.toMap(JobHandler::type, Function.identity()));
        this.workers = Math.max(1, properties.workers());
    }

    @Override
    public void start() {
        running = true;
        executor = Executors.newFixedThreadPool(workers, Thread.ofPlatform().name("job-", 0).factory());
        for (int i = 0; i < workers; i++) {
            executor.submit(this::consume);
        }
    }

    @Override
    public void stop() {
        running = false;
        if (executor != null) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    /** Chaque exécutant garde sa propre connexion : l'attente d'une tâche (BRPOP) la bloque. */
    private void consume() {
        StatefulRedisConnection<String, String> connection = null;
        while (running) {
            try {
                if (connection == null) {
                    connection = ((RedisClient) redisFactory.getRequiredNativeClient()).connect();
                }
                KeyValue<String, String> next = connection.sync().brpop(1, JobQueue.REDIS_LIST);
                if (next != null && next.hasValue()) {
                    process(UUID.fromString(next.getValue()));
                }
            } catch (RuntimeException e) {
                if (running) {
                    log.warn("File de tâches indisponible : {}", e.getMessage());
                    sleep(Duration.ofSeconds(2));
                }
            }
        }
        if (connection != null) {
            connection.close();
        }
    }

    void process(UUID id) {
        claim(id).ifPresent(job -> {
            JobHandler handler = handlers.get(job.type());
            if (handler == null) {
                finish(job.id(), "FAILED", "Aucun traitement pour le type " + job.type());
                return;
            }
            JsonNode payload = json.readTree(job.payload());
            try {
                TenantContext.call(job.tenantId(), () -> {
                    handler.handle(payload);
                    return null;
                });
                finish(job.id(), "DONE", null);
            } catch (Exception e) {
                log.warn("Tâche {} ({}) en échec, tentative {} : {}", job.id(), job.type(), job.attempts(), e.toString());
                if (job.attempts() >= handler.maxAttempts()) {
                    finish(job.id(), "FAILED", e.toString());
                    TenantContext.run(job.tenantId(), () -> handler.onFinalFailure(payload, e));
                } else {
                    retry(job, e);
                }
            }
        });
    }

    private Optional<Claimed> claim(UUID id) {
        Timestamp now = Timestamp.from(clock.instant());
        return jdbc.sql("""
                update background_job
                set status = 'RUNNING', attempts = attempts + 1, locked_until = :lease
                where id = :id and ((status = 'PENDING' and run_after <= :now)
                                 or (status = 'RUNNING' and locked_until < :now))
                returning id, tenant_id, type, payload::text as payload, attempts
                """)
                .param("id", id)
                .param("now", now)
                .param("lease", Timestamp.from(clock.instant().plus(LEASE)))
                .query((row, i) -> new Claimed(row.getObject("id", UUID.class), row.getObject("tenant_id", UUID.class),
                        row.getString("type"), row.getString("payload"), row.getInt("attempts")))
                .optional();
    }

    private void finish(UUID id, String status, String error) {
        jdbc.sql("""
                update background_job set status = :status, locked_until = null, last_error = :error,
                    finished_at = :now where id = :id
                """)
                .param("status", status)
                .param("error", truncate(error))
                .param("now", Timestamp.from(clock.instant()))
                .param("id", id)
                .update();
    }

    private void retry(Claimed job, Exception error) {
        // Attente croissante : 10 s, 20 s, 40 s, 80 s…
        Duration delay = Duration.ofSeconds(10L << Math.min(job.attempts() - 1, 10));
        jdbc.sql("""
                update background_job set status = 'PENDING', locked_until = null, last_error = :error,
                    run_after = :runAfter where id = :id
                """)
                .param("error", truncate(error.toString()))
                .param("runAfter", Timestamp.from(clock.instant().plus(delay)))
                .param("id", job.id())
                .update();
    }

    /** Reprend les tâches différées arrivées à échéance et les tâches dont l'exécutant a disparu. */
    @Scheduled(fixedDelayString = "${talenthub.jobs.sweep-interval}")
    void sweep() {
        Timestamp now = Timestamp.from(clock.instant());
        jdbc.sql("""
                select id from background_job
                where (status = 'PENDING' and run_after <= :now and created_at < :grace)
                   or (status = 'RUNNING' and locked_until < :now)
                order by run_after limit 500
                """)
                .param("now", now)
                .param("grace", Timestamp.from(clock.instant().minusSeconds(10)))
                .query(UUID.class)
                .list()
                .forEach(queue::push);
    }

    @Scheduled(cron = "0 17 3 * * *")
    void purgeFinishedJobs() {
        jdbc.sql("delete from background_job where status = 'DONE' and finished_at < :before")
                .param("before", Timestamp.from(clock.instant().minus(Duration.ofDays(7))))
                .update();
    }

    private static String truncate(String text) {
        return text == null || text.length() <= 2000 ? text : text.substring(0, 2000);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

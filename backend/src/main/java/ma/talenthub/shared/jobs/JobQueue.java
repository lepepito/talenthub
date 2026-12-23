package ma.talenthub.shared.jobs;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.shared.Ids;
import ma.talenthub.shared.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * File de tâches de fond. La tâche est d'abord notée en base, dans la même transaction que l'action
 * qui la crée, puis annoncée au worker par Redis. Si Redis perd le message, le balayage périodique
 * la retrouve : aucune tâche validée n'est perdue.
 */
@Component
public class JobQueue {

    static final String REDIS_LIST = "talenthub:jobs";

    private static final Logger log = LoggerFactory.getLogger(JobQueue.class);

    private final JdbcClient jdbc;
    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Clock clock;

    JobQueue(JdbcClient jdbc, StringRedisTemplate redis, JsonMapper json, Clock clock) {
        this.jdbc = jdbc;
        this.redis = redis;
        this.json = json;
        this.clock = clock;
    }

    /** Les données de la tâche ne contiennent que des identifiants, jamais de données personnelles. */
    @Transactional(propagation = Propagation.REQUIRED)
    public UUID enqueue(String type, Map<String, ?> payload) {
        return enqueue(type, payload, clock.instant());
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public UUID enqueue(String type, Map<String, ?> payload, Instant runAfter) {
        UUID id = Ids.next();
        jdbc.sql("""
                insert into background_job (id, tenant_id, type, payload, status, run_after, created_at)
                values (:id, :tenant, :type, cast(:payload as jsonb), 'PENDING', :runAfter, :now)
                """)
                .param("id", id)
                .param("tenant", TenantContext.require())
                .param("type", type)
                .param("payload", json.writeValueAsString(payload))
                .param("runAfter", Timestamp.from(runAfter))
                .param("now", Timestamp.from(clock.instant()))
                .update();
        if (!runAfter.isAfter(clock.instant())) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    push(id);
                }
            });
        }
        return id;
    }

    /**
     * Retire les messages d'erreur de ces tâches : ils peuvent citer une adresse (refus SMTP par
     * exemple), à effacer avec le reste des données d'une personne.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public void forgetErrors(String type, String payloadKey, Collection<UUID> values) {
        if (values.isEmpty()) {
            return;
        }
        jdbc.sql("""
                update background_job set last_error = null
                where tenant_id = :tenant and type = :type and payload ->> cast(:key as text) in (:values)
                """)
                .param("tenant", TenantContext.require())
                .param("type", type)
                .param("key", payloadKey)
                .param("values", values.stream().map(UUID::toString).toList())
                .update();
    }

    void push(UUID id) {
        try {
            redis.opsForList().leftPush(REDIS_LIST, id.toString());
        } catch (RuntimeException e) {
            log.warn("Redis indisponible, la tâche {} sera reprise par le balayage : {}", id, e.getMessage());
        }
    }
}

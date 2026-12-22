package ma.talenthub.shared.tenant;

import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Exécute un travail « au nom » d'une entreprise, dans une nouvelle transaction.
 *
 * <p>Utilisé quand l'entreprise ne vient pas du jeton de l'utilisateur : connexion, site carrière,
 * portail candidat, tâches du worker. La nouvelle transaction garantit que PostgreSQL reçoit bien
 * la nouvelle valeur.
 */
@Component
public class TenantScope {

    private final TransactionTemplate newTransaction;

    public TenantScope(PlatformTransactionManager transactionManager) {
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public <T> T execute(UUID tenantId, Supplier<T> work) {
        return TenantContext.call(tenantId, () -> newTransaction.execute(status -> work.get()));
    }

    public void run(UUID tenantId, Runnable work) {
        TenantContext.run(tenantId, () -> newTransaction.executeWithoutResult(status -> work.run()));
    }
}

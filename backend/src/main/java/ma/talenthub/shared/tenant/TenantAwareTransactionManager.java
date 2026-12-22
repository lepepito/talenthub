package ma.talenthub.shared.tenant;

import jakarta.persistence.EntityManagerFactory;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionDefinition;

/**
 * Au début de chaque transaction, transmet l'entreprise courante à PostgreSQL (variable
 * {@code app.tenant_id}) pour que la sécurité au niveau des lignes (RLS) s'applique.
 *
 * <p>{@code set_config(..., true)} limite la valeur à la transaction : elle disparaît au commit,
 * et ne peut donc pas suivre la connexion lorsqu'elle retourne dans le pool.
 */
class TenantAwareTransactionManager extends JpaTransactionManager {

    TenantAwareTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        String tenant = TenantContext.current().map(UUID::toString).orElse("");
        Connection connection = DataSourceUtils.getConnection(Objects.requireNonNull(getDataSource()));
        try (PreparedStatement statement = connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
            statement.setString(1, tenant);
            statement.execute();
        } catch (SQLException e) {
            throw new CannotCreateTransactionException("Impossible de fixer l'entreprise courante", e);
        }
    }
}

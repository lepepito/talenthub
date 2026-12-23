package ma.talenthub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import ma.talenthub.support.IntegrationTest;
import org.junit.jupiter.api.Test;

/**
 * La deuxième barrière : même une requête SQL sans filtre, envoyée avec le compte de
 * l'application, ne voit que l'entreprise courante.
 */
class RowLevelSecurityIT extends IntegrationTest {

    /**
     * Tables qui portent un tenant_id mais sont consultées avant de connaître l'entreprise : connexion,
     * et file des tâches de fond (identifiants uniquement).
     */
    private static final List<String> WITHOUT_RLS = List.of("login_identity", "refresh_token", "background_job");

    @Test
    void postgresFiltersRowsEvenWithoutAnyWhereClause() throws Exception {
        Tenant a = registerCompany("RLS Alpha");
        Tenant b = registerCompany("RLS Beta");

        try (Connection connection = appConnection()) {
            connection.setAutoCommit(false);
            assertThat(count(connection, "select count(*) from app_user")).isZero();
            assertThat(count(connection, "select count(*) from audit_event")).isZero();

            use(connection, a.companyId());
            assertThat(count(connection, "select count(*) from app_user")).isEqualTo(1);
            assertThat(count(connection,
                    "select count(*) from app_user where tenant_id = '" + b.companyId() + "'")).isZero();
            try (Statement statement = connection.createStatement()) {
                assertThat(statement.executeUpdate("update app_user set full_name = 'piraté' where id = '"
                        + b.adminId() + "'")).isZero();
            }
            connection.rollback();
        }
    }

    @Test
    void billingIsVisibleToItsCompanyAndToTheServiceEditorOnly() throws Exception {
        Tenant a = registerCompany("RLS Zeta");
        Tenant b = registerCompany("RLS Eta");
        String platform = platformAdmin().companyId().toString();

        try (Connection connection = appConnection()) {
            connection.setAutoCommit(false);
            assertThat(count(connection, "select count(*) from subscription")).isZero();
            use(connection, a.companyId());
            assertThat(count(connection, "select count(*) from subscription")).isEqualTo(1);
            try (Statement statement = connection.createStatement()) {
                assertThat(statement.executeUpdate("update subscription set plan_code = 'ENTREPRISE' "
                        + "where company_id = '" + b.companyId() + "'")).isZero();
            }
            use(connection, UUID.fromString(platform));
            assertThat(count(connection, "select count(*) from subscription where company_id in ('"
                    + a.companyId() + "', '" + b.companyId() + "')")).isEqualTo(2);
            connection.rollback();
        }
    }

    @Test
    void aRowCannotBeWrittenForAnotherCompany() throws Exception {
        Tenant a = registerCompany("RLS Gamma");
        Tenant b = registerCompany("RLS Delta");

        try (Connection connection = appConnection()) {
            connection.setAutoCommit(false);
            use(connection, a.companyId());
            assertThatThrownBy(() -> {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("insert into audit_event (id, tenant_id, actor_type, action, "
                            + "entity_type, created_at, version) values ('" + UUID.randomUUID() + "', '"
                            + b.companyId() + "', 'SYSTEM', 'x', 'x', now(), 0)");
                }
            }).isInstanceOf(SQLException.class).hasMessageContaining("row-level security");
            connection.rollback();
        }
    }

    @Test
    void theAuditLogCannotBeAltered() throws Exception {
        Tenant a = registerCompany("RLS Epsilon");

        try (Connection connection = appConnection()) {
            connection.setAutoCommit(false);
            use(connection, a.companyId());
            assertThatThrownBy(() -> {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("delete from audit_event");
                }
            }).isInstanceOf(SQLException.class).hasMessageContaining("permission denied");
            connection.rollback();
        }
    }

    @Test
    void everyTableWithATenantColumnIsProtected() throws Exception {
        List<String> unprotected = new ArrayList<>();
        try (Connection connection = appConnection();
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("""
                        select c.relname
                        from pg_class c
                        join pg_attribute a on a.attrelid = c.oid and a.attname = 'tenant_id' and not a.attisdropped
                        join pg_namespace n on n.oid = c.relnamespace
                        where c.relkind in ('r', 'p') and n.nspname = 'public'
                          and not (c.relrowsecurity and c.relforcerowsecurity)
                        """)) {
            while (rows.next()) {
                unprotected.add(rows.getString(1));
            }
        }
        assertThat(unprotected).containsExactlyInAnyOrderElementsOf(WITHOUT_RLS);
    }

    private static Connection appConnection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), "talenthub_app", "talenthub_app");
    }

    private static void use(Connection connection, UUID tenantId) throws SQLException {
        try (var statement = connection.prepareStatement("select set_config('app.tenant_id', ?, true)")) {
            statement.setString(1, tenantId.toString());
            statement.execute();
        }
    }

    private static long count(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
            rows.next();
            return rows.getLong(1);
        }
    }
}

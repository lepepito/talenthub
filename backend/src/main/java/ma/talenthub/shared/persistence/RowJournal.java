package ma.talenthub.shared.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.sql.Array;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Journal des lignes qu'une opération réversible modifie, tenu par la base (migration V21). Tant qu'il
 * est ouvert, chaque ligne changée ou supprimée sur les tables surveillées est notée ;
 * {@link #revert} le rejoue à l'envers.
 *
 * <p>Toutes les méthodes s'utilisent dans la transaction de l'opération.
 */
@Component
public class RowJournal {

    /** Lignes remises dans leur état d'avant, et lignes laissées telles quelles car modifiées depuis. */
    public record Reverted(int restored, int keptAsChanged) {
    }

    private record Change(String table, UUID rowId, List<String> columns, String before, String after) {
    }

    private static final Set<String> TABLES = Set.of("candidate", "candidate_document", "consent",
            "job_application", "message", "candidate_message", "note", "evaluation", "evaluation_access",
            "assessment_session", "interview", "hiring_decision", "offer_letter", "candidate_tag",
            "talent_pool_member", "reminder");
    private static final Set<String> WITH_UPDATE_DATE = Set.of("candidate", "job_application", "evaluation");
    private static final Pattern COLUMN = Pattern.compile("[a-z][a-z0-9_]*");

    private final JdbcTemplate jdbc;

    @PersistenceContext
    private EntityManager entities;

    RowJournal(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Note désormais, sous cet identifiant, ce que la transaction modifie. */
    public void start(UUID journalId) {
        write(journalId.toString());
    }

    public void stop() {
        write("");
    }

    private void write(String journalId) {
        requireTransaction();
        // Les écritures en attente partent avant le changement : elles n'appartiennent qu'à un côté.
        entities.flush();
        jdbc.queryForObject("select set_config('app.journal_id', ?, true)", String.class, journalId);
    }

    /**
     * Rejoue le journal à l'envers. Une valeur modifiée depuis est conservée, une ligne supprimée depuis
     * n'est pas recréée. Une contrainte violée par la restauration d'une valeur fait tout échouer.
     * Les objets déjà chargés sont oubliés : ils ne reflètent plus la base.
     */
    public Reverted revert(UUID journalId) {
        requireTransaction();
        entities.flush();
        List<Change> changes = jdbc.query("""
                select table_name, row_id, before::text, after::text,
                       array(select jsonb_object_keys(after)) as columns
                  from row_change where journal_id = ? order by id desc""",
                (rs, i) -> new Change(rs.getString("table_name"), rs.getObject("row_id", UUID.class),
                        strings(rs.getArray("columns")), rs.getString("before"), rs.getString("after")),
                journalId);
        int restored = 0;
        int kept = 0;
        for (Change change : changes) {
            if (!TABLES.contains(change.table()) || !change.columns().stream().allMatch(c -> COLUMN.matcher(c)
                    .matches())) {
                throw new IllegalStateException("Journal inattendu pour la table " + change.table());
            }
            if (change.after() == null ? recreate(change) : restore(change)) {
                restored++;
            } else {
                kept++;
            }
        }
        entities.clear();
        return new Reverted(restored, kept);
    }

    /** Efface le journal : après une annulation, ou quand les données personnelles sont effacées. */
    public void forget(UUID journalId) {
        jdbc.update("delete from row_change where journal_id = ?", journalId);
    }

    /** Chaque colonne n'est remise que si elle vaut encore ce que l'opération y avait mis. */
    private boolean restore(Change change) {
        String assignments = change.columns().stream()
                .map(c -> "\"%1$s\" = case when t.\"%1$s\" is not distinct from a.\"%1$s\" then b.\"%1$s\" "
                        .formatted(c) + "else t.\"%s\" end".formatted(c))
                .collect(Collectors.joining(", "));
        String fullyRestored = change.columns().stream()
                .map(c -> "t.\"%1$s\" is not distinct from b.\"%1$s\"".formatted(c))
                .collect(Collectors.joining(" and "));
        String table = change.table();
        String sql = "update " + table + " t set " + assignments + ", version = t.version + 1"
                + (WITH_UPDATE_DATE.contains(table) ? ", updated_at = now()" : "")
                + " from jsonb_populate_record(null::" + table + ", ?::jsonb) b, "
                + "jsonb_populate_record(null::" + table + ", ?::jsonb) a"
                + " where t.id = ? returning " + fullyRestored;
        List<Boolean> result = jdbc.queryForList(sql, Boolean.class, change.before(), change.after(),
                change.rowId());
        return result.size() == 1 && Boolean.TRUE.equals(result.getFirst());
    }

    /**
     * Recrée une ligne supprimée (une étiquette ou une place dans un vivier devenues doubles). Si ce
     * n'est plus possible, par exemple parce que le vivier a disparu, elle reste supprimée.
     */
    private boolean recreate(Change change) {
        jdbc.execute("savepoint row_recreate");
        try {
            int inserted = jdbc.update("insert into " + change.table() + " select * from jsonb_populate_record(null::"
                    + change.table() + ", ?::jsonb) on conflict do nothing", change.before());
            jdbc.execute("release savepoint row_recreate");
            return inserted == 1;
        } catch (DataIntegrityViolationException e) {
            jdbc.execute("rollback to savepoint row_recreate");
            return false;
        }
    }

    private static List<String> strings(Array array) throws SQLException {
        return array == null ? List.of() : List.of((String[]) array.getArray());
    }

    private static void requireTransaction() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Le journal s'utilise dans une transaction");
        }
    }
}

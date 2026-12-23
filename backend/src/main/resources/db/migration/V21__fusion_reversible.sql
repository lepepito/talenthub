-- Fusion de doublons réversible (B4). Pendant une fusion, la base note elle-même chaque ligne que la
-- fusion modifie ou supprime, quel que soit le module qui l'écrit : l'annulation rejoue ce journal à
-- l'envers, sans écraser ce qui a changé depuis.
CREATE TABLE candidate_merge (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid        NOT NULL REFERENCES company (id),
    kept_id             uuid        NOT NULL,
    absorbed_id         uuid        NOT NULL,
    merged_by           uuid        NOT NULL,
    closed_applications jsonb       NOT NULL DEFAULT '{}',  -- candidature fermée -> candidature gardée
    undone_by           uuid,
    undone_at           timestamptz,
    created_at          timestamptz NOT NULL,
    version             bigint      NOT NULL,
    FOREIGN KEY (tenant_id, kept_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, absorbed_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, merged_by) REFERENCES app_user (tenant_id, id)
);
CREATE INDEX merge_by_candidate ON candidate_merge (tenant_id, kept_id, created_at DESC);
CALL protect_tenant_table('candidate_merge');

CREATE TABLE row_change (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,  -- ordre des changements
    tenant_id  uuid        NOT NULL REFERENCES company (id),
    journal_id uuid        NOT NULL,
    table_name varchar(63) NOT NULL,
    row_id     uuid        NOT NULL,
    before     jsonb       NOT NULL,  -- colonnes modifiées seulement, ou la ligne entière si supprimée
    after      jsonb                  -- nul : ligne supprimée
);
CREATE INDEX row_change_journal ON row_change (tenant_id, journal_id, id);
CALL protect_tenant_table('row_change');

GRANT SELECT, INSERT, UPDATE ON candidate_merge TO talenthub_app;
GRANT SELECT, INSERT, DELETE ON row_change TO talenthub_app;

CREATE FUNCTION record_row_change() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    journal  uuid  := current_setting('app.journal_id')::uuid;
    new_row  jsonb;
    previous jsonb;
    changed  jsonb;
BEGIN
    IF TG_OP = 'DELETE' THEN
        INSERT INTO row_change (tenant_id, journal_id, table_name, row_id, before)
        VALUES (OLD.tenant_id, journal, TG_TABLE_NAME, OLD.id, to_jsonb(OLD));
        RETURN NULL;
    END IF;
    new_row := to_jsonb(NEW);
    -- La version et la date de mise à jour changent à chaque écriture : elles ne se restaurent pas.
    SELECT jsonb_object_agg(key, value), jsonb_object_agg(key, new_row -> key)
      INTO previous, changed
      FROM jsonb_each(to_jsonb(OLD))
     WHERE key NOT IN ('version', 'updated_at') AND new_row -> key IS DISTINCT FROM value;
    IF previous IS NOT NULL THEN
        INSERT INTO row_change (tenant_id, journal_id, table_name, row_id, before, after)
        VALUES (NEW.tenant_id, journal, TG_TABLE_NAME, NEW.id, previous, changed);
    END IF;
    RETURN NULL;
END $$;

-- Surveille une table (colonnes id, tenant_id et version attendues). Sans journal ouvert, le
-- déclencheur ne s'exécute pas.
CREATE PROCEDURE journal_table(target regclass)
    LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('CREATE TRIGGER row_journal AFTER UPDATE OR DELETE ON %s FOR EACH ROW '
        || 'WHEN (coalesce(current_setting(''app.journal_id'', true), '''') <> '''') '
        || 'EXECUTE FUNCTION record_row_change()', target);
END $$;

CALL journal_table('candidate');
CALL journal_table('candidate_document');
CALL journal_table('consent');
CALL journal_table('job_application');
CALL journal_table('message');
CALL journal_table('candidate_message');
CALL journal_table('note');
CALL journal_table('evaluation');
CALL journal_table('evaluation_access');
CALL journal_table('assessment_session');
CALL journal_table('interview');
CALL journal_table('hiring_decision');
CALL journal_table('offer_letter');
CALL journal_table('candidate_tag');
CALL journal_table('talent_pool_member');
CALL journal_table('reminder');
-- Pas candidate_access : une session de l'espace candidat supprimée ne se recrée pas.

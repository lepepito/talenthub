-- Détection et fusion des doublons (B4).

-- Nom ou ville comparable : sans casse ni accents, mots triés (« BENNANI Salma » = « salma bennani »).
CREATE FUNCTION match_key(value text) RETURNS text LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE AS $$
    SELECT string_agg(part, ' ' ORDER BY part)
    FROM regexp_split_to_table(
             translate(lower(value), 'àâäáãéèêëíîïóôöõúùûüçñ', 'aaaaaeeeeiiioooouuuucn'), '[[:space:]''’._-]+') AS part
    WHERE part <> ''
$$;

ALTER TABLE candidate
    ADD COLUMN name_key    text GENERATED ALWAYS AS (match_key(first_name || ' ' || last_name)) STORED,
    ADD COLUMN city_key    text GENERATED ALWAYS AS (match_key(city)) STORED,
    -- Profil absorbé par un autre : conservé pour que son adresse mène au bon profil.
    ADD COLUMN merged_into uuid,
    ADD COLUMN merged_at   timestamptz,
    ADD FOREIGN KEY (tenant_id, merged_into) REFERENCES candidate (tenant_id, id);
CREATE INDEX candidate_name_key ON candidate (tenant_id, name_key);
CREATE INDEX candidate_merged ON candidate (tenant_id, merged_into) WHERE merged_into IS NOT NULL;
CREATE INDEX document_by_hash ON candidate_document (tenant_id, sha256);

-- « Ce ne sont pas les mêmes personnes » : la paire n'est plus proposée.
CREATE TABLE duplicate_dismissal (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid        NOT NULL REFERENCES company (id),
    first_candidate_id  uuid        NOT NULL,
    second_candidate_id uuid        NOT NULL,
    dismissed_by        uuid        NOT NULL,
    created_at          timestamptz NOT NULL,
    version             bigint      NOT NULL,
    UNIQUE (tenant_id, first_candidate_id, second_candidate_id),
    FOREIGN KEY (tenant_id, first_candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, second_candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CALL protect_tenant_table('duplicate_dismissal');
GRANT SELECT, INSERT, UPDATE, DELETE ON duplicate_dismissal TO talenthub_app;

-- Deux candidatures à la même offre après fusion : l'une est gardée, l'autre conservée et fermée.
ALTER TABLE job_application DROP CONSTRAINT job_application_status_check;
ALTER TABLE job_application ADD CONSTRAINT job_application_status_check
    CHECK (status IN ('ACTIVE', 'HIRED', 'REJECTED', 'WITHDRAWN', 'MERGED'));
ALTER TABLE job_application
    ADD COLUMN merged_into uuid,
    ADD FOREIGN KEY (tenant_id, merged_into) REFERENCES job_application (tenant_id, id) ON DELETE SET NULL (merged_into);

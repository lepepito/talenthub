-- Contrôle d'équité (C6) : un questionnaire facultatif, que le score ne lit jamais et qui ne
-- ressort qu'en chiffres agrégés.
ALTER TABLE company ADD COLUMN equity_questionnaire boolean NOT NULL DEFAULT false;

CREATE TABLE self_declaration (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    application_id uuid        NOT NULL,
    gender         varchar(6)  CHECK (gender IN ('FEMALE', 'MALE')),
    age_range      varchar(10) CHECK (age_range IN ('UNDER_25', 'FROM_25', 'FROM_35', 'FROM_45')),
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    CHECK (gender IS NOT NULL OR age_range IS NOT NULL),
    UNIQUE (tenant_id, application_id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE
);
CALL protect_tenant_table('self_declaration');

GRANT SELECT, INSERT, UPDATE, DELETE ON self_declaration TO talenthub_app;

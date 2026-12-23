-- Score d'adéquation (C3, C4), prétentions et disponibilité.

ALTER TABLE job_application
    ADD COLUMN score           integer CHECK (score BETWEEN 0 AND 100),
    ADD COLUMN expected_salary integer CHECK (expected_salary >= 0),
    ADD COLUMN availability    varchar(20) CHECK (availability IN ('IMMEDIATE', 'ONE_MONTH', 'THREE_MONTHS', 'LATER'));

CREATE TABLE match_score (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    application_id uuid        NOT NULL,
    score          integer CHECK (score BETWEEN 0 AND 100),
    computed_score integer CHECK (computed_score BETWEEN 0 AND 100),
    criteria       jsonb       NOT NULL,
    corrections    jsonb       NOT NULL,
    model_version  integer     NOT NULL,
    computed_at    timestamptz NOT NULL,
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    UNIQUE (tenant_id, application_id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE
);
CALL protect_tenant_table('match_score');

GRANT SELECT, INSERT, UPDATE, DELETE ON match_score TO talenthub_app;

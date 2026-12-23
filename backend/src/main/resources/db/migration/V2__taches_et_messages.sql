-- File de tâches de fond et messagerie.

-- Sans sécurité par ligne : le worker doit voir les tâches de toutes les entreprises, et une tâche
-- ne contient que des identifiants.
CREATE TABLE background_job (
    id           uuid PRIMARY KEY,
    tenant_id    uuid         NOT NULL,
    type         varchar(60)  NOT NULL,
    payload      jsonb        NOT NULL,
    status       varchar(10)  NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'DONE', 'FAILED')),
    attempts     integer      NOT NULL DEFAULT 0,
    run_after    timestamptz  NOT NULL,
    locked_until timestamptz,
    last_error   varchar(2000),
    created_at   timestamptz  NOT NULL,
    finished_at  timestamptz
);
CREATE INDEX background_job_open ON background_job (run_after) WHERE status IN ('PENDING', 'RUNNING');

CREATE TABLE message_template (
    id           uuid PRIMARY KEY,
    tenant_id    uuid         NOT NULL REFERENCES company (id),
    template_key varchar(60)  NOT NULL,
    locale       varchar(5)   NOT NULL CHECK (locale IN ('fr', 'ar', 'en')),
    name         varchar(120) NOT NULL,
    subject      varchar(200) NOT NULL,
    body         text         NOT NULL,
    created_at   timestamptz  NOT NULL,
    version      bigint       NOT NULL,
    UNIQUE (tenant_id, template_key, locale)
);
CALL protect_tenant_table('message_template');

-- Historique des échanges ; rattaché à une candidature (clé ajoutée avec la table des candidatures).
CREATE TABLE message (
    id             uuid PRIMARY KEY,
    tenant_id      uuid         NOT NULL REFERENCES company (id),
    application_id uuid,
    candidate_id   uuid,
    template_key   varchar(60),
    to_email       varchar(254) NOT NULL,
    to_name        varchar(250) NOT NULL,
    locale         varchar(5)   NOT NULL,
    subject        varchar(250) NOT NULL,
    body           text         NOT NULL,
    status         varchar(10)  NOT NULL CHECK (status IN ('QUEUED', 'SENT', 'FAILED')),
    error          varchar(2000),
    sent_at        timestamptz,
    sent_by        uuid,
    created_at     timestamptz  NOT NULL,
    version        bigint       NOT NULL
);
CREATE INDEX message_by_application ON message (tenant_id, application_id, created_at DESC);
CALL protect_tenant_table('message');

GRANT SELECT, INSERT, UPDATE, DELETE ON background_job, message_template, message TO talenthub_app;

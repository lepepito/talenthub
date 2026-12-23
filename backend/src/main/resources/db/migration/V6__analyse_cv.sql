-- Analyse des CV (C1, C2).

CREATE TABLE cv_analysis (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    document_id    uuid        NOT NULL,
    status         varchar(10) NOT NULL CHECK (status IN ('PENDING', 'DONE', 'FAILED')),
    method         varchar(10) CHECK (method IN ('TEXT', 'OCR', 'MANUAL')),
    language       varchar(5),
    content        text,
    profile        jsonb       NOT NULL,
    edited         boolean     NOT NULL,
    error          varchar(300),
    parser_version integer     NOT NULL,
    analyzed_at    timestamptz,
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    UNIQUE (tenant_id, document_id),
    FOREIGN KEY (tenant_id, document_id) REFERENCES candidate_document (tenant_id, id) ON DELETE CASCADE
);
CALL protect_tenant_table('cv_analysis');

CREATE INDEX application_by_document ON job_application (tenant_id, cv_document_id)
    WHERE cv_document_id IS NOT NULL;

GRANT SELECT, INSERT, UPDATE, DELETE ON cv_analysis TO talenthub_app;

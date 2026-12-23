-- Clés d'accès des partenaires (A4) : un site d'emploi ou un cabinet envoie des candidatures par
-- l'API, attribuées à sa source. Seule l'empreinte de la clé est gardée ; l'entreprise est lue dans
-- la clé elle-même, pour que la recherche reste soumise à l'isolation.

CREATE TABLE api_key (
    id           uuid PRIMARY KEY,
    tenant_id    uuid        NOT NULL REFERENCES company (id),
    name         varchar(60) NOT NULL,
    channel      varchar(20) NOT NULL CHECK (channel IN ('JOB_BOARD', 'SOCIAL_NETWORK', 'REFERRAL', 'AGENCY')),
    hint         varchar(8)  NOT NULL,
    key_hash     varchar(64) NOT NULL,
    created_by   uuid        NOT NULL,
    last_used_at timestamptz,
    revoked_at   timestamptz,
    created_at   timestamptz NOT NULL,
    version      bigint      NOT NULL,
    UNIQUE (tenant_id, key_hash),
    FOREIGN KEY (tenant_id, created_by) REFERENCES app_user (tenant_id, id)
);
CALL protect_tenant_table('api_key');

GRANT SELECT, INSERT, UPDATE ON api_key TO talenthub_app;

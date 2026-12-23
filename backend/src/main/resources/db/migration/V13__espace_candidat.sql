-- Espace candidat : connexion sans mot de passe et réponses des candidats.

-- Lien de connexion reçu par e-mail (usage unique, court) puis session du navigateur. Seule une
-- empreinte du jeton est gardée : la base ne permet pas de se faire passer pour un candidat.
CREATE TABLE candidate_access (
    id           uuid         PRIMARY KEY,
    tenant_id    uuid         NOT NULL REFERENCES company (id),
    candidate_id uuid         NOT NULL,
    kind         varchar(10)  NOT NULL CHECK (kind IN ('LINK', 'SESSION')),
    token_hash   varchar(64)  NOT NULL,
    expires_at   timestamptz  NOT NULL,
    used_at      timestamptz,
    created_at   timestamptz  NOT NULL,
    version      bigint       NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX candidate_access_token ON candidate_access (tenant_id, token_hash);
CREATE INDEX candidate_access_by_candidate ON candidate_access (tenant_id, candidate_id);
CALL protect_tenant_table('candidate_access');

-- Réponses des candidats, envoyées depuis leur lien de suivi ou leur espace.
CREATE TABLE candidate_message (
    id             uuid          PRIMARY KEY,
    tenant_id      uuid          NOT NULL REFERENCES company (id),
    application_id uuid          NOT NULL,
    candidate_id   uuid          NOT NULL,
    body           varchar(5000) NOT NULL,
    read_at        timestamptz,
    read_by        uuid,
    created_at     timestamptz   NOT NULL,
    version        bigint        NOT NULL,
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX candidate_message_by_application ON candidate_message (tenant_id, application_id, created_at);
CREATE INDEX candidate_message_unread ON candidate_message (tenant_id, application_id) WHERE read_at IS NULL;
CALL protect_tenant_table('candidate_message');

GRANT SELECT, INSERT, UPDATE, DELETE ON candidate_access, candidate_message TO talenthub_app;

-- Les réponses et les e-mails d'une candidature absorbée par fusion restent dans le fil de celle
-- qui est conservée : on les retrouve par ce lien.
CREATE INDEX job_application_merged ON job_application (tenant_id, merged_into) WHERE merged_into IS NOT NULL;

-- Travail d'équipe sur une candidature (B7) et viviers de talents (B6).

CREATE TABLE note (
    id             uuid PRIMARY KEY,
    tenant_id      uuid          NOT NULL REFERENCES company (id),
    application_id uuid          NOT NULL,
    author_id      uuid          NOT NULL,
    -- Les collègues cités y figurent sous la forme « @{identifiant} », remplacée à l'affichage.
    body           varchar(5000) NOT NULL,
    created_at     timestamptz   NOT NULL,
    version        bigint        NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, author_id) REFERENCES app_user (tenant_id, id)
);
CREATE INDEX note_by_application ON note (tenant_id, application_id, created_at DESC);
CALL protect_tenant_table('note');

CREATE TABLE note_mention (
    id         uuid PRIMARY KEY,
    tenant_id  uuid        NOT NULL REFERENCES company (id),
    note_id    uuid        NOT NULL,
    user_id    uuid        NOT NULL,
    read_at    timestamptz,
    created_at timestamptz NOT NULL,
    version    bigint      NOT NULL,
    UNIQUE (tenant_id, note_id, user_id),
    FOREIGN KEY (tenant_id, note_id) REFERENCES note (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX note_mention_unread ON note_mention (tenant_id, user_id) WHERE read_at IS NULL;
CALL protect_tenant_table('note_mention');

CREATE TABLE note_attachment (
    id           uuid PRIMARY KEY,
    tenant_id    uuid         NOT NULL REFERENCES company (id),
    note_id      uuid         NOT NULL,
    filename     varchar(120) NOT NULL,
    content_type varchar(100) NOT NULL,
    size_bytes   bigint       NOT NULL,
    storage_key  varchar(200) NOT NULL,
    created_at   timestamptz  NOT NULL,
    version      bigint       NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, note_id) REFERENCES note (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX note_attachment_by_note ON note_attachment (tenant_id, note_id);
CALL protect_tenant_table('note_attachment');

CREATE TABLE candidate_tag (
    id           uuid PRIMARY KEY,
    tenant_id    uuid        NOT NULL REFERENCES company (id),
    candidate_id uuid        NOT NULL,
    label        varchar(40) NOT NULL,
    created_at   timestamptz NOT NULL,
    version      bigint      NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CREATE UNIQUE INDEX candidate_tag_label ON candidate_tag (tenant_id, candidate_id, lower(label));
CALL protect_tenant_table('candidate_tag');

CREATE TABLE talent_pool (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL REFERENCES company (id),
    name        varchar(80) NOT NULL,
    description varchar(500),
    created_by  uuid        NOT NULL,
    created_at  timestamptz NOT NULL,
    version     bigint      NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, created_by) REFERENCES app_user (tenant_id, id)
);
CREATE UNIQUE INDEX talent_pool_name ON talent_pool (tenant_id, lower(name));
CALL protect_tenant_table('talent_pool');

-- N'y entrent que des personnes qui ont accepté que leur profil soit gardé ; le retrait de cet
-- accord les en sort.
CREATE TABLE talent_pool_member (
    id           uuid PRIMARY KEY,
    tenant_id    uuid        NOT NULL REFERENCES company (id),
    pool_id      uuid        NOT NULL,
    candidate_id uuid        NOT NULL,
    added_by     uuid        NOT NULL,
    created_at   timestamptz NOT NULL,
    version      bigint      NOT NULL,
    UNIQUE (tenant_id, pool_id, candidate_id),
    FOREIGN KEY (tenant_id, pool_id) REFERENCES talent_pool (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, added_by) REFERENCES app_user (tenant_id, id)
);
CREATE INDEX talent_pool_member_by_candidate ON talent_pool_member (tenant_id, candidate_id);
CALL protect_tenant_table('talent_pool_member');

-- Relance à faire à une date ; la personne chargée est prévenue le jour venu.
CREATE TABLE reminder (
    id             uuid PRIMARY KEY,
    tenant_id      uuid         NOT NULL REFERENCES company (id),
    candidate_id   uuid         NOT NULL,
    application_id uuid,
    assignee_id    uuid         NOT NULL,
    due_on         date         NOT NULL,
    note           varchar(500) NOT NULL,
    created_by     uuid         NOT NULL,
    notified_at    timestamptz,
    done_at        timestamptz,
    done_by        uuid,
    created_at     timestamptz  NOT NULL,
    version        bigint       NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, assignee_id) REFERENCES app_user (tenant_id, id),
    FOREIGN KEY (tenant_id, created_by) REFERENCES app_user (tenant_id, id)
);
CREATE INDEX reminder_open ON reminder (tenant_id, assignee_id, due_on) WHERE done_at IS NULL;
CREATE INDEX reminder_by_candidate ON reminder (tenant_id, candidate_id);
CALL protect_tenant_table('reminder');

GRANT SELECT, INSERT, UPDATE, DELETE ON note, note_mention, note_attachment, candidate_tag, talent_pool,
    talent_pool_member, reminder TO talenthub_app;

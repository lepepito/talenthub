-- Tests en ligne (D5) : QCM, exercices de code et questions ouvertes, en temps limité.

-- La bibliothèque de tests de l'entreprise. Les questions (options, bonnes réponses) sont en JSON :
-- elles se lisent et s'enregistrent toujours ensemble.
CREATE TABLE assessment (
    id               uuid PRIMARY KEY,
    tenant_id        uuid          NOT NULL REFERENCES company (id),
    title            varchar(150)  NOT NULL,
    instructions     varchar(3000),
    language         varchar(2)    NOT NULL CHECK (language IN ('fr', 'en', 'ar')),
    duration_minutes integer       NOT NULL CHECK (duration_minutes BETWEEN 1 AND 240),
    pass_score       integer       CHECK (pass_score BETWEEN 1 AND 100),
    questions        jsonb         NOT NULL,
    archived_at      timestamptz,
    created_at       timestamptz   NOT NULL,
    version          bigint        NOT NULL,
    UNIQUE (tenant_id, id)
);
CALL protect_tenant_table('assessment');

-- Un test envoyé à un candidat. Le contenu est figé à l'envoi : modifier la bibliothèque ne change
-- pas un test déjà reçu.
CREATE TABLE assessment_session (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid          NOT NULL REFERENCES company (id),
    assessment_id      uuid          NOT NULL,
    application_id     uuid          NOT NULL,
    stage_id           uuid,
    status             varchar(9)    NOT NULL
        CHECK (status IN ('SENT', 'STARTED', 'SUBMITTED', 'GRADED', 'CANCELLED', 'EXPIRED')),
    content            jsonb         NOT NULL,
    locale             varchar(2)    NOT NULL CHECK (locale IN ('fr', 'en', 'ar')),
    duration_minutes   integer       NOT NULL,
    extra_time_percent integer       NOT NULL DEFAULT 0 CHECK (extra_time_percent IN (0, 25, 50, 100)),
    pass_score         integer,
    sent_by            uuid,
    sent_at            timestamptz   NOT NULL,
    expires_at         timestamptz   NOT NULL,
    started_at         timestamptz,
    due_at             timestamptz,
    submitted_at       timestamptz,
    answers            jsonb,
    grades             jsonb,
    score              integer       CHECK (score BETWEEN 0 AND 100),
    grading_comment    varchar(2000),
    graded_by          uuid,
    graded_at          timestamptz,
    created_at         timestamptz   NOT NULL,
    version            bigint        NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, assessment_id) REFERENCES assessment (tenant_id, id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE
);
-- Un seul envoi en cours du même test par candidature.
CREATE UNIQUE INDEX assessment_session_open ON assessment_session (tenant_id, application_id, assessment_id)
    WHERE status IN ('SENT', 'STARTED');
CREATE INDEX assessment_session_by_application ON assessment_session (tenant_id, application_id, created_at);
CREATE INDEX assessment_session_to_grade ON assessment_session (tenant_id, submitted_at) WHERE status = 'SUBMITTED';
CALL protect_tenant_table('assessment_session');

GRANT SELECT, INSERT, UPDATE, DELETE ON assessment, assessment_session TO talenthub_app;

-- Une étape « test » du pipeline peut envoyer un test à l'arrivée du candidat, et le faire passer à
-- l'étape suivante quand le seuil de réussite est atteint. Jamais de refus automatique.
ALTER TABLE pipeline_stage ADD COLUMN assessment_id uuid;
ALTER TABLE pipeline_stage ADD FOREIGN KEY (tenant_id, assessment_id) REFERENCES assessment (tenant_id, id);
ALTER TABLE pipeline_stage DROP CONSTRAINT pipeline_stage_auto_advance_check;
ALTER TABLE pipeline_stage ADD CONSTRAINT pipeline_stage_auto_advance_check
    CHECK (auto_advance IN ('NONE', 'KNOCKOUT_PASSED', 'TEST_PASSED'));

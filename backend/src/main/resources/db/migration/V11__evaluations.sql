-- Grilles d'évaluation par étape et évaluations indépendantes (D4).

-- La grille réglée par l'équipe pour une étape ; sans ligne, la grille par défaut s'applique.
CREATE TABLE scorecard (
    id         uuid PRIMARY KEY,
    tenant_id  uuid        NOT NULL REFERENCES company (id),
    offer_id   uuid        NOT NULL,
    stage_id   uuid        NOT NULL,
    criteria   jsonb       NOT NULL,
    updated_by uuid        NOT NULL,
    updated_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    version    bigint      NOT NULL,
    UNIQUE (tenant_id, stage_id),
    FOREIGN KEY (tenant_id, offer_id) REFERENCES offer (tenant_id, id) ON DELETE CASCADE
);
CALL protect_tenant_table('scorecard');

-- stage_id sans clé étrangère : une étape retirée du pipeline ne doit pas emporter ce qui y a été jugé.
CREATE TABLE evaluation (
    id             uuid PRIMARY KEY,
    tenant_id      uuid         NOT NULL REFERENCES company (id),
    application_id uuid         NOT NULL,
    stage_id       uuid         NOT NULL,
    stage_name     varchar(80)  NOT NULL,
    evaluator_id   uuid         NOT NULL,
    ratings        jsonb        NOT NULL,  -- libellé et poids copiés au moment de la saisie
    comment        varchar(4000),
    recommendation varchar(10)  CHECK (recommendation IN ('STRONG_NO', 'NO', 'YES', 'STRONG_YES')),
    submitted_at   timestamptz,            -- nul : brouillon, visible de son seul auteur
    updated_at     timestamptz  NOT NULL,
    created_at     timestamptz  NOT NULL,
    version        bigint       NOT NULL,
    UNIQUE (tenant_id, application_id, stage_id, evaluator_id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, evaluator_id) REFERENCES app_user (tenant_id, id),
    CHECK (submitted_at IS NULL OR recommendation IS NOT NULL)
);
CREATE INDEX evaluation_by_evaluator ON evaluation (tenant_id, evaluator_id);
CALL protect_tenant_table('evaluation');

-- Avis demandés, et avis des autres consultés sans donner le sien.
CREATE TABLE evaluation_access (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    application_id uuid        NOT NULL,
    stage_id       uuid        NOT NULL,
    user_id        uuid        NOT NULL,
    requested_by   uuid,
    requested_at   timestamptz,
    revealed_at    timestamptz,
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    UNIQUE (tenant_id, application_id, stage_id, user_id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE,
    CHECK (requested_at IS NOT NULL OR revealed_at IS NOT NULL)
);
CREATE INDEX evaluation_access_by_user ON evaluation_access (tenant_id, user_id);
CALL protect_tenant_table('evaluation_access');

GRANT SELECT, INSERT, UPDATE, DELETE ON scorecard, evaluation, evaluation_access TO talenthub_app;

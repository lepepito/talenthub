-- Candidats, consentements, pipelines et candidatures (B1, B2, B7, E2).

CREATE TABLE candidate (
    id               uuid PRIMARY KEY,
    tenant_id        uuid         NOT NULL REFERENCES company (id),
    first_name       varchar(80)  NOT NULL,
    last_name        varchar(80)  NOT NULL,
    email            varchar(254),
    email_normalized varchar(254),
    phone            varchar(40),
    phone_normalized varchar(20),
    city             varchar(80),
    locale           varchar(5),
    updated_at       timestamptz  NOT NULL,
    last_activity_at timestamptz  NOT NULL,
    created_at       timestamptz  NOT NULL,
    version          bigint       NOT NULL,
    UNIQUE (tenant_id, id)
);
-- Une adresse e-mail désigne un seul profil par entreprise (détection des doublons, §6).
CREATE UNIQUE INDEX candidate_email ON candidate (tenant_id, email_normalized) WHERE email_normalized IS NOT NULL;
CREATE INDEX candidate_phone ON candidate (tenant_id, phone_normalized) WHERE phone_normalized IS NOT NULL;
CALL protect_tenant_table('candidate');

CREATE TABLE candidate_document (
    id           uuid PRIMARY KEY,
    tenant_id    uuid         NOT NULL REFERENCES company (id),
    candidate_id uuid         NOT NULL,
    kind         varchar(15)  NOT NULL CHECK (kind IN ('CV', 'COVER_LETTER', 'OTHER')),
    filename     varchar(120) NOT NULL,
    content_type varchar(100) NOT NULL,
    size_bytes   bigint       NOT NULL,
    sha256       varchar(64)  NOT NULL,
    storage_key  varchar(200) NOT NULL,
    created_at   timestamptz  NOT NULL,
    version      bigint       NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX document_by_candidate ON candidate_document (tenant_id, candidate_id, created_at DESC);
CALL protect_tenant_table('candidate_document');

CREATE TABLE consent (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    candidate_id   uuid        NOT NULL,
    application_id uuid,
    purpose        varchar(20) NOT NULL CHECK (purpose IN ('APPLICATION', 'TALENT_POOL', 'AGENCY_SHARING')),
    text_version   varchar(20) NOT NULL,
    locale         varchar(5)  NOT NULL,
    ip             varchar(45),
    granted_at     timestamptz NOT NULL,
    withdrawn_at   timestamptz,
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX consent_by_candidate ON consent (tenant_id, candidate_id);
CALL protect_tenant_table('consent');

-- Étapes d'un pipeline ; sans offre, elles forment le modèle de l'entreprise.
CREATE TABLE pipeline_stage (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    offer_id       uuid,
    position       integer     NOT NULL,
    name           varchar(60) NOT NULL,
    kind           varchar(10) NOT NULL
        CHECK (kind IN ('SCREENING', 'PHONE', 'TEST', 'INTERVIEW', 'OFFER', 'HIRED', 'OTHER')),
    email_template varchar(80),
    auto_advance   varchar(20) NOT NULL CHECK (auto_advance IN ('NONE', 'KNOCKOUT_PASSED')),
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, offer_id) REFERENCES offer (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX stage_by_offer ON pipeline_stage (tenant_id, offer_id, position);
CALL protect_tenant_table('pipeline_stage');

CREATE TABLE job_application (
    id                uuid PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES company (id),
    offer_id          uuid         NOT NULL,
    candidate_id      uuid         NOT NULL,
    stage_id          uuid         NOT NULL,
    status            varchar(10)  NOT NULL CHECK (status IN ('ACTIVE', 'HIRED', 'REJECTED', 'WITHDRAWN')),
    source            varchar(20)  NOT NULL CHECK (source IN
        ('CAREER_SITE', 'MANUAL', 'REFERRAL', 'JOB_BOARD', 'SOCIAL_NETWORK', 'AGENCY')),
    source_detail     varchar(120),
    cv_document_id    uuid,
    cover_letter      text,
    answers           jsonb        NOT NULL DEFAULT '[]',
    knockout_status   varchar(10)  NOT NULL
        CHECK (knockout_status IN ('PASSED', 'TO_REVIEW', 'OVERRIDDEN', 'CONFIRMED')),
    knockout_reasons  jsonb        NOT NULL DEFAULT '[]',
    locale            varchar(5)   NOT NULL,
    tracking_version  integer      NOT NULL,
    applied_at        timestamptz  NOT NULL,
    stage_changed_at  timestamptz  NOT NULL,
    updated_at        timestamptz  NOT NULL,
    rejection_reason  varchar(20),
    rejection_comment varchar(2000),
    created_at        timestamptz  NOT NULL,
    version           bigint       NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, offer_id) REFERENCES offer (tenant_id, id),
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id),
    FOREIGN KEY (tenant_id, stage_id) REFERENCES pipeline_stage (tenant_id, id),
    FOREIGN KEY (tenant_id, cv_document_id) REFERENCES candidate_document (tenant_id, id)
        ON DELETE SET NULL (cv_document_id)
);
-- Une seule candidature en cours par offre et par candidat (§6).
CREATE UNIQUE INDEX one_open_application ON job_application (tenant_id, offer_id, candidate_id)
    WHERE status IN ('ACTIVE', 'HIRED');
CREATE INDEX application_by_offer ON job_application (tenant_id, offer_id, applied_at DESC);
CREATE INDEX application_by_candidate ON job_application (tenant_id, candidate_id);
CREATE INDEX application_by_stage ON job_application (tenant_id, stage_id);
CALL protect_tenant_table('job_application');

CREATE TABLE application_event (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    application_id uuid        NOT NULL,
    type           varchar(30) NOT NULL,
    actor_id       uuid,
    details        jsonb       NOT NULL DEFAULT '{}',
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX event_by_application ON application_event (tenant_id, application_id, created_at DESC);
CALL protect_tenant_table('application_event');

-- Les messages (V2) se rattachent désormais à une candidature existante.
ALTER TABLE message ADD FOREIGN KEY (tenant_id, application_id)
    REFERENCES job_application (tenant_id, id) ON DELETE CASCADE;

GRANT SELECT, INSERT, UPDATE, DELETE
    ON candidate, candidate_document, consent, pipeline_stage, job_application, application_event TO talenthub_app;

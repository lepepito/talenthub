-- Entretiens et synchronisation des agendas (D1, D2, D3).

-- Disponibilités et agenda externe (CalDAV) de chaque membre de l'équipe.
CREATE TABLE agenda (
    id            uuid PRIMARY KEY,
    tenant_id     uuid         NOT NULL REFERENCES company (id),
    user_id       uuid         NOT NULL,
    time_zone     varchar(60)  NOT NULL,
    work_days     integer      NOT NULL CHECK (work_days BETWEEN 1 AND 127),  -- un bit par jour, lundi = 1
    day_start     time         NOT NULL,
    day_end       time         NOT NULL,
    break_start   time,
    break_end     time,
    calendar_url  varchar(700),
    calendar_name varchar(200),
    username      varchar(200),
    secret        bytea,        -- mot de passe d'application, chiffré (AES-GCM)
    status        varchar(13)  NOT NULL CHECK (status IN ('NOT_CONNECTED', 'CONNECTED', 'ERROR')),
    last_sync_at  timestamptz,
    last_error    varchar(500),
    created_at    timestamptz  NOT NULL,
    version       bigint       NOT NULL,
    UNIQUE (tenant_id, user_id),
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE,
    CHECK (day_start < day_end),
    CHECK ((break_start IS NULL) = (break_end IS NULL)),
    CHECK ((status = 'NOT_CONNECTED') = (calendar_url IS NULL))
);
CALL protect_tenant_table('agenda');

CREATE TABLE interview (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid         NOT NULL REFERENCES company (id),
    application_id      uuid         NOT NULL,
    stage_id            uuid,
    mode                varchar(6)   NOT NULL CHECK (mode IN ('VIDEO', 'ONSITE', 'PHONE')),
    location            varchar(500),                    -- adresse, ou lien de visioconférence
    duration_minutes    integer      NOT NULL CHECK (duration_minutes BETWEEN 15 AND 480),
    note                varchar(1000),                   -- mot du recruteur au candidat
    status              varchar(9)   NOT NULL CHECK (status IN ('PROPOSED', 'CONFIRMED', 'CANCELLED')),
    attention           varchar(30),                     -- ce qui demande une action du recruteur
    starts_at           timestamptz,
    ends_at             timestamptz,
    candidate_time_zone varchar(60),
    candidate_message   varchar(1000),
    sequence            integer      NOT NULL DEFAULT 0, -- SEQUENCE iCalendar : augmente à chaque changement d'horaire
    created_by          uuid         NOT NULL,
    confirmed_at        timestamptz,
    cancelled_at        timestamptz,
    reminded_at         timestamptz,
    checked_at          timestamptz,                     -- dernière comparaison avec les agendas
    created_at          timestamptz  NOT NULL,
    version             bigint       NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    CHECK (status <> 'CONFIRMED' OR (starts_at IS NOT NULL AND ends_at IS NOT NULL))
);
CREATE INDEX interview_by_application ON interview (tenant_id, application_id);
CREATE INDEX interview_upcoming ON interview (tenant_id, status, starts_at);
CALL protect_tenant_table('interview');

CREATE TABLE interview_participant (
    id                uuid PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES company (id),
    interview_id      uuid         NOT NULL,
    user_id           uuid         NOT NULL,
    mandatory         boolean      NOT NULL,
    -- NONE : pas d'agenda relié ; PENDING : événement à écrire.
    calendar_state    varchar(8)   NOT NULL
        CHECK (calendar_state IN ('NONE', 'PENDING', 'OK', 'MOVED', 'DELETED', 'CONFLICT', 'ERROR')),
    event_url         varchar(900),
    event_etag        varchar(200),
    observed_start    timestamptz,                       -- horaire lu dans son agenda s'il l'a déplacé
    observed_end      timestamptz,
    conflicts         jsonb        NOT NULL DEFAULT '[]', -- plages occupées qui chevauchent l'entretien
    ignored_conflicts jsonb        NOT NULL DEFAULT '[]',
    booked_from       timestamptz,
    booked_to         timestamptz,
    created_at        timestamptz  NOT NULL,
    version           bigint       NOT NULL,
    UNIQUE (interview_id, user_id),
    FOREIGN KEY (tenant_id, interview_id) REFERENCES interview (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id),
    CHECK ((booked_from IS NULL) = (booked_to IS NULL)),
    -- La base refuse de réserver deux fois la même personne au même moment, même quand deux
    -- candidats confirment à la même seconde.
    EXCLUDE USING gist (user_id WITH =, tstzrange(booked_from, booked_to) WITH &&) WHERE (booked_from IS NOT NULL)
);
CREATE INDEX participant_by_user ON interview_participant (tenant_id, user_id);
CALL protect_tenant_table('interview_participant');

CREATE TABLE interview_slot (
    id           uuid PRIMARY KEY,
    tenant_id    uuid        NOT NULL REFERENCES company (id),
    interview_id uuid        NOT NULL,
    starts_at    timestamptz NOT NULL,
    ends_at      timestamptz NOT NULL,
    status       varchar(11) NOT NULL CHECK (status IN ('OFFERED', 'CHOSEN', 'UNAVAILABLE', 'DISCARDED')),
    created_at   timestamptz NOT NULL,
    version      bigint      NOT NULL,
    FOREIGN KEY (tenant_id, interview_id) REFERENCES interview (tenant_id, id) ON DELETE CASCADE,
    CHECK (starts_at < ends_at)
);
CREATE INDEX slot_by_interview ON interview_slot (tenant_id, interview_id, starts_at);
CALL protect_tenant_table('interview_slot');

-- Les invitations (.ics) partent avec les e-mails d'entretien.
ALTER TABLE message ADD COLUMN calendar text;
ALTER TABLE message ADD COLUMN calendar_method varchar(10);

GRANT SELECT, INSERT, UPDATE, DELETE ON agenda, interview, interview_participant, interview_slot TO talenthub_app;

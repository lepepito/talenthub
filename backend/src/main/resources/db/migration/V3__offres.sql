-- Offres d'emploi (A1). Les critères et questions sont des documents JSON propres à chaque offre.

CREATE TABLE offer (
    id                   uuid PRIMARY KEY,
    tenant_id            uuid         NOT NULL REFERENCES company (id),
    slug                 varchar(140) NOT NULL,
    title                varchar(150) NOT NULL,
    summary              varchar(300),
    description          text         NOT NULL DEFAULT '',
    language             varchar(5)   NOT NULL CHECK (language IN ('fr', 'ar', 'en')),
    translations         jsonb        NOT NULL DEFAULT '{}',
    department           varchar(80),
    city                 varchar(80),
    country              varchar(2)   NOT NULL DEFAULT 'MA',
    work_mode            varchar(10)  NOT NULL CHECK (work_mode IN ('ONSITE', 'HYBRID', 'REMOTE')),
    contract_type        varchar(20)  NOT NULL
        CHECK (contract_type IN ('CDI', 'CDD', 'INTERNSHIP', 'APPRENTICESHIP', 'ANAPEC', 'FREELANCE')),
    duration_months      integer CHECK (duration_months BETWEEN 1 AND 120),
    salary_min           integer CHECK (salary_min >= 0),
    salary_max           integer CHECK (salary_max >= 0),
    salary_currency      varchar(3)   NOT NULL DEFAULT 'MAD',
    salary_period        varchar(5)   NOT NULL DEFAULT 'MONTH' CHECK (salary_period IN ('MONTH', 'YEAR')),
    salary_public        boolean      NOT NULL DEFAULT false,
    min_experience_years integer      NOT NULL DEFAULT 0 CHECK (min_experience_years BETWEEN 0 AND 50),
    education_level      varchar(10)  NOT NULL DEFAULT 'NONE',
    skills               jsonb        NOT NULL DEFAULT '[]',
    languages            jsonb        NOT NULL DEFAULT '[]',
    questions            jsonb        NOT NULL DEFAULT '[]',
    status               varchar(10)  NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'ARCHIVED')),
    published_at         timestamptz,
    closes_on            date,
    closed_at            timestamptz,
    recruiter_id         uuid,
    manager_id           uuid,
    created_at           timestamptz  NOT NULL,
    updated_at           timestamptz  NOT NULL,
    version              bigint       NOT NULL,
    UNIQUE (tenant_id, slug),
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, recruiter_id) REFERENCES app_user (tenant_id, id),
    FOREIGN KEY (tenant_id, manager_id) REFERENCES app_user (tenant_id, id)
);
CREATE INDEX offer_by_status ON offer (tenant_id, status, created_at DESC);
CALL protect_tenant_table('offer');

GRANT SELECT, INSERT, UPDATE, DELETE ON offer TO talenthub_app;

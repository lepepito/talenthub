-- Socle : entreprises, utilisateurs, connexion, journal d'audit.
--
-- Trois barrières isolent les entreprises :
--   1. Hibernate filtre chaque requête sur tenant_id (@TenantId) ;
--   2. PostgreSQL applique en plus la sécurité au niveau des lignes (RLS) : l'application se
--      connecte avec le rôle talenthub_app, qui n'est pas propriétaire et ne peut pas la contourner ;
--   3. des clés étrangères composées (tenant_id, id) empêchent de lier des données de deux entreprises.

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- Entreprise de la transaction en cours, posée par l'application (set_config). NULL = aucune.
CREATE FUNCTION current_tenant() RETURNS uuid
    LANGUAGE sql STABLE
    AS $$ SELECT nullif(current_setting('app.tenant_id', true), '')::uuid $$;

-- Active la RLS sur une table qui possède une colonne tenant_id.
CREATE PROCEDURE protect_tenant_table(target regclass)
    LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', target);
    EXECUTE format('ALTER TABLE %s FORCE ROW LEVEL SECURITY', target);
    EXECUTE format('CREATE POLICY tenant_isolation ON %s USING (tenant_id = current_tenant()) '
        || 'WITH CHECK (tenant_id = current_tenant())', target);
END $$;

CREATE TABLE company (
    id               uuid PRIMARY KEY,
    name             varchar(120) NOT NULL,
    slug             varchar(80)  NOT NULL UNIQUE,
    type             varchar(20)  NOT NULL CHECK (type IN ('EMPLOYER', 'AGENCY', 'PLATFORM')),
    default_locale   varchar(5)   NOT NULL DEFAULT 'fr' CHECK (default_locale IN ('fr', 'ar', 'en')),
    timezone         varchar(60)  NOT NULL DEFAULT 'Africa/Casablanca',
    brand_color      varchar(7)   NOT NULL,
    career_domain    varchar(190) UNIQUE,
    career_intro     varchar(2000),
    retention_months integer      NOT NULL DEFAULT 24 CHECK (retention_months BETWEEN 1 AND 60),
    created_at       timestamptz  NOT NULL,
    version          bigint       NOT NULL
);

CREATE TABLE app_user (
    id            uuid PRIMARY KEY,
    tenant_id     uuid         NOT NULL REFERENCES company (id),
    email         varchar(254) NOT NULL,
    password_hash varchar(100) NOT NULL,
    full_name     varchar(120) NOT NULL,
    role          varchar(30)  NOT NULL
        CHECK (role IN ('COMPANY_ADMIN', 'RECRUITER', 'HIRING_MANAGER', 'SERVICE_ADMIN')),
    active        boolean      NOT NULL DEFAULT true,
    locale        varchar(5)   NOT NULL DEFAULT 'fr',
    last_login_at timestamptz,
    created_at    timestamptz  NOT NULL,
    version       bigint       NOT NULL,
    UNIQUE (tenant_id, email),
    UNIQUE (tenant_id, id)
);
CALL protect_tenant_table('app_user');

-- Consultées avant de connaître l'entreprise (connexion) : sans RLS, et réduites au minimum.
CREATE TABLE login_identity (
    email     varchar(254) PRIMARY KEY,
    user_id   uuid NOT NULL,
    tenant_id uuid NOT NULL,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE
);

CREATE TABLE refresh_token (
    id          uuid PRIMARY KEY,
    family_id   uuid        NOT NULL,
    user_id     uuid        NOT NULL,
    tenant_id   uuid        NOT NULL,
    token_hash  varchar(64) NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    revoked_at  timestamptz,
    replaced_by uuid,
    created_at  timestamptz NOT NULL,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX refresh_token_family ON refresh_token (family_id);
CREATE INDEX refresh_token_user ON refresh_token (user_id);

CREATE TABLE audit_event (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL REFERENCES company (id),
    actor_id    uuid,
    actor_type  varchar(20) NOT NULL,
    action      varchar(60) NOT NULL,
    entity_type varchar(40) NOT NULL,
    entity_id   uuid,
    ip          varchar(45),
    details     jsonb       NOT NULL DEFAULT '{}',
    created_at  timestamptz NOT NULL,
    version     bigint      NOT NULL
);
CREATE INDEX audit_event_by_date ON audit_event (tenant_id, created_at DESC);
CREATE INDEX audit_event_by_entity ON audit_event (tenant_id, entity_type, entity_id);
CALL protect_tenant_table('audit_event');

-- Droits du compte applicatif. Le journal d'audit est en ajout seul.
GRANT USAGE ON SCHEMA public TO talenthub_app;
GRANT SELECT, INSERT, UPDATE ON company TO talenthub_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON app_user, login_identity, refresh_token TO talenthub_app;
GRANT SELECT, INSERT ON audit_event TO talenthub_app;

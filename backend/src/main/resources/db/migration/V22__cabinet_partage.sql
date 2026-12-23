-- Cabinets de recrutement : leurs clients, et le partage d'un candidat avec son accord.

-- Carnet des clients d'un cabinet ; ses offres s'y rattachent. Privé au cabinet.
CREATE TABLE agency_client (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES company (id),
    name       varchar(120) NOT NULL,
    created_at timestamptz  NOT NULL,
    version    bigint       NOT NULL,
    UNIQUE (tenant_id, id)
);
CREATE UNIQUE INDEX agency_client_name ON agency_client (tenant_id, lower(name));
CALL protect_tenant_table('agency_client');
GRANT SELECT, INSERT, UPDATE, DELETE ON agency_client TO talenthub_app;

ALTER TABLE offer ADD COLUMN client_id uuid;
ALTER TABLE offer ADD CONSTRAINT offer_client
    FOREIGN KEY (tenant_id, client_id) REFERENCES agency_client (tenant_id, id);
CREATE INDEX offer_by_client ON offer (tenant_id, client_id) WHERE client_id IS NOT NULL;

-- Lien entre le compte d'un cabinet et celui d'un client : la seule donnée lue par deux entreprises.
CREATE TABLE agency_partnership (
    id         uuid PRIMARY KEY,
    agency_id  uuid        NOT NULL REFERENCES company (id),
    client_id  uuid        NOT NULL REFERENCES company (id),
    contact_id uuid        NOT NULL,
    status     varchar(10) NOT NULL CHECK (status IN ('INVITED', 'ACTIVE', 'DECLINED', 'ENDED')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    version    bigint      NOT NULL,
    CHECK (agency_id <> client_id),
    FOREIGN KEY (agency_id, contact_id) REFERENCES agency_client (tenant_id, id)
);
CREATE UNIQUE INDEX partnership_open ON agency_partnership (agency_id, client_id)
    WHERE status IN ('INVITED', 'ACTIVE');
CREATE UNIQUE INDEX partnership_contact ON agency_partnership (agency_id, contact_id)
    WHERE status IN ('INVITED', 'ACTIVE');
CREATE INDEX partnership_by_client ON agency_partnership (client_id);
ALTER TABLE agency_partnership ENABLE ROW LEVEL SECURITY;
ALTER TABLE agency_partnership FORCE ROW LEVEL SECURITY;
CREATE POLICY parties_read ON agency_partnership FOR SELECT
    USING (agency_id = current_tenant() OR client_id = current_tenant());
CREATE POLICY agency_invites ON agency_partnership FOR INSERT
    WITH CHECK (agency_id = current_tenant() AND status = 'INVITED');
CREATE POLICY parties_update ON agency_partnership FOR UPDATE
    USING (agency_id = current_tenant() OR client_id = current_tenant())
    WITH CHECK (agency_id = current_tenant() OR client_id = current_tenant());
GRANT SELECT, INSERT, UPDATE ON agency_partnership TO talenthub_app;

-- Même si l'application se trompait, un cabinet ne peut pas accepter à la place de son client.
CREATE FUNCTION guard_partnership() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.agency_id <> OLD.agency_id OR NEW.client_id <> OLD.client_id THEN
        RAISE EXCEPTION 'Les parties d''un partenariat ne changent pas' USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.status = 'ACTIVE' AND OLD.status <> 'ACTIVE' AND NEW.client_id IS DISTINCT FROM current_tenant() THEN
        RAISE EXCEPTION 'Seul le client accepte une invitation' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER partnership_guard BEFORE UPDATE ON agency_partnership
    FOR EACH ROW EXECUTE FUNCTION guard_partnership();

-- Demande de partage, chez le cabinet. Rien n'est transmis tant que le candidat n'a pas accepté.
CREATE TABLE profile_share (
    id             uuid PRIMARY KEY,
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    partnership_id uuid        NOT NULL REFERENCES agency_partnership (id),
    client_id      uuid        NOT NULL REFERENCES company (id),
    candidate_id   uuid        NOT NULL,
    document_id    uuid,
    presentation   varchar(2000),
    status         varchar(10) NOT NULL
        CHECK (status IN ('REQUESTED', 'ACCEPTED', 'DECLINED', 'CANCELLED', 'WITHDRAWN')),
    requested_by   uuid        NOT NULL,
    expires_at     timestamptz NOT NULL,
    answered_at    timestamptz,
    withdrawn_at   timestamptz,
    delivered_at   timestamptz,
    created_at     timestamptz NOT NULL,
    version        bigint      NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, document_id) REFERENCES candidate_document (tenant_id, id)
        ON DELETE SET NULL (document_id),
    FOREIGN KEY (tenant_id, requested_by) REFERENCES app_user (tenant_id, id)
);
CREATE UNIQUE INDEX share_pending ON profile_share (tenant_id, candidate_id, client_id) WHERE status = 'REQUESTED';
CREATE INDEX share_by_candidate ON profile_share (tenant_id, candidate_id, created_at DESC);
CALL protect_tenant_table('profile_share');
GRANT SELECT, INSERT, UPDATE ON profile_share TO talenthub_app;

-- Profil reçu par un client : une copie, séparée de ses candidats tant qu'il ne l'ajoute pas à une offre.
CREATE TABLE received_profile (
    id              uuid PRIMARY KEY,
    tenant_id       uuid         NOT NULL REFERENCES company (id),
    share_id        uuid         NOT NULL UNIQUE,
    agency_id       uuid         NOT NULL REFERENCES company (id),
    agency_name     varchar(120) NOT NULL,
    first_name      varchar(80),
    last_name       varchar(80),
    email           varchar(254),
    phone           varchar(40),
    city            varchar(120),
    locale          varchar(5)   NOT NULL,
    presentation    varchar(2000),
    cv_filename     varchar(120),
    cv_content_type varchar(100),
    cv_key          varchar(200),
    status          varchar(10)  NOT NULL
        CHECK (status IN ('NEW', 'ADDED', 'DISMISSED', 'WITHDRAWN', 'ERASED')),
    candidate_id    uuid,
    application_id  uuid,
    created_at      timestamptz  NOT NULL,
    version         bigint       NOT NULL,
    FOREIGN KEY (tenant_id, candidate_id) REFERENCES candidate (tenant_id, id) ON DELETE SET NULL (candidate_id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id)
        ON DELETE SET NULL (application_id)
);
CREATE INDEX received_by_status ON received_profile (tenant_id, status, created_at DESC);
CREATE INDEX received_by_candidate ON received_profile (tenant_id, candidate_id) WHERE candidate_id IS NOT NULL;
CALL protect_tenant_table('received_profile');
GRANT SELECT, INSERT, UPDATE ON received_profile TO talenthub_app;

-- Une fusion de doublons annulée rend aussi leurs partages à chaque personne.
CALL journal_table('profile_share');
CALL journal_table('received_profile');

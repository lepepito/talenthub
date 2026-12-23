-- Circuit de validation d'une offre avant publication (A2), configuré par chaque entreprise.
-- Sans étape configurée, les offres se publient directement.

CREATE TABLE offer_approval_rule (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL REFERENCES company (id),
    position    int         NOT NULL,
    name        varchar(80) NOT NULL,
    approver_id uuid        NOT NULL,
    created_at  timestamptz NOT NULL,
    version     bigint      NOT NULL,
    FOREIGN KEY (tenant_id, approver_id) REFERENCES app_user (tenant_id, id)
);
CALL protect_tenant_table('offer_approval_rule');

-- Les étapes sont figées à la demande : changer le circuit ne touche pas les demandes en cours.
CREATE TABLE offer_approval (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid          NOT NULL REFERENCES company (id),
    offer_id            uuid          NOT NULL,
    status              varchar(20)   NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    requested_by        uuid          NOT NULL,
    note                varchar(1000),
    budget              int           CHECK (budget >= 0),
    currency            varchar(3)    NOT NULL,
    fingerprint         varchar(64)   NOT NULL,
    steps               jsonb         NOT NULL,
    current_approver_id uuid,
    offer_changed       boolean       NOT NULL,
    decided_at          timestamptz,
    created_at          timestamptz   NOT NULL,
    version             bigint        NOT NULL,
    FOREIGN KEY (tenant_id, offer_id) REFERENCES offer (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, requested_by) REFERENCES app_user (tenant_id, id)
);
CREATE UNIQUE INDEX offer_approval_one_pending ON offer_approval (tenant_id, offer_id) WHERE status = 'PENDING';
CREATE INDEX offer_approval_by_offer ON offer_approval (tenant_id, offer_id, created_at);
CREATE INDEX offer_approval_waiting ON offer_approval (tenant_id, current_approver_id) WHERE status = 'PENDING';
CALL protect_tenant_table('offer_approval');

GRANT SELECT, INSERT, UPDATE, DELETE ON offer_approval_rule TO talenthub_app;
GRANT SELECT, INSERT, UPDATE ON offer_approval TO talenthub_app;

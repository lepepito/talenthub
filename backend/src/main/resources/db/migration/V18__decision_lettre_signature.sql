-- Décision collégiale, lettre d'offre et signature en ligne (D6).

-- Un message confidentiel (lien de connexion ou de signature, code) garde son texte complet,
-- chiffré, seulement jusqu'à l'envoi ; l'historique n'en montre qu'une version masquée.
ALTER TABLE message ADD COLUMN sealed_body bytea;

-- Une personne de l'équipe ouvre la décision et désigne qui donne son avis.
CREATE TABLE hiring_decision (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES company (id),
    application_id  uuid          NOT NULL,
    status          varchar(9)    NOT NULL CHECK (status IN ('OPEN', 'DECIDED', 'CANCELLED')),
    question        varchar(500),
    opened_by       uuid          NOT NULL,
    outcome         varchar(6)    CHECK (outcome IN ('HIRE', 'REJECT')),
    conclusion      varchar(2000),
    decided_by      uuid,
    decided_at      timestamptz,
    created_at      timestamptz   NOT NULL,
    version         bigint        NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    CHECK ((status = 'DECIDED') = (outcome IS NOT NULL))
);
CREATE UNIQUE INDEX hiring_decision_open ON hiring_decision (tenant_id, application_id) WHERE status = 'OPEN';
CREATE INDEX hiring_decision_by_application ON hiring_decision (tenant_id, application_id, created_at);
CALL protect_tenant_table('hiring_decision');

CREATE TABLE decision_vote (
    id           uuid PRIMARY KEY,
    tenant_id    uuid          NOT NULL REFERENCES company (id),
    decision_id  uuid          NOT NULL,
    user_id      uuid          NOT NULL,
    choice       varchar(8)    CHECK (choice IN ('FAVOR', 'RESERVED', 'AGAINST')),
    comment      varchar(2000),
    voted_at     timestamptz,
    created_at   timestamptz   NOT NULL,
    version      bigint        NOT NULL,
    UNIQUE (tenant_id, decision_id, user_id),
    FOREIGN KEY (tenant_id, decision_id) REFERENCES hiring_decision (tenant_id, id) ON DELETE CASCADE,
    FOREIGN KEY (tenant_id, user_id) REFERENCES app_user (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX decision_vote_waiting ON decision_vote (tenant_id, user_id) WHERE choice IS NULL;
CALL protect_tenant_table('decision_vote');

-- Modèles de lettre de l'entreprise ; la plateforme en fournit un par langue.
CREATE TABLE letter_template (
    id          uuid PRIMARY KEY,
    tenant_id   uuid          NOT NULL REFERENCES company (id),
    name        varchar(120)  NOT NULL,
    locale      varchar(2)    NOT NULL CHECK (locale IN ('fr', 'en', 'ar')),
    body        text          NOT NULL CHECK (char_length(body) <= 20000),
    created_at  timestamptz   NOT NULL,
    version     bigint        NOT NULL,
    UNIQUE (tenant_id, locale, name)
);
CALL protect_tenant_table('letter_template');

-- La lettre est figée à l'envoi ; la signature ajoute une copie avec son certificat.
CREATE TABLE offer_letter (
    id               uuid PRIMARY KEY,
    tenant_id        uuid          NOT NULL REFERENCES company (id),
    application_id   uuid          NOT NULL,
    locale           varchar(2)    NOT NULL CHECK (locale IN ('fr', 'en', 'ar')),
    status           varchar(9)    NOT NULL CHECK (status IN ('DRAFT', 'SENT', 'SIGNED', 'DECLINED', 'CANCELLED')),
    content          text          NOT NULL CHECK (char_length(content) <= 20000),
    respond_by       date          NOT NULL,
    created_by       uuid          NOT NULL,
    sent_at          timestamptz,
    viewed_at        timestamptz,
    signed_at        timestamptz,
    declined_at      timestamptz,
    decline_reason   varchar(1000),
    signer_name      varchar(200),
    signer_ip        varchar(64),
    signer_agent     varchar(300),
    document_key     varchar(200),
    document_sha256  varchar(64),
    signed_key       varchar(200),
    code_hash        varchar(64),
    code_expires_at  timestamptz,
    code_attempts    integer       NOT NULL,
    created_at       timestamptz   NOT NULL,
    version          bigint        NOT NULL,
    UNIQUE (tenant_id, id),
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE,
    CHECK (status <> 'SIGNED' OR signed_at IS NOT NULL)
);
-- Une seule lettre en cours par candidature.
CREATE UNIQUE INDEX offer_letter_active ON offer_letter (tenant_id, application_id) WHERE status IN ('DRAFT', 'SENT');
CREATE INDEX offer_letter_by_application ON offer_letter (tenant_id, application_id, created_at);
CALL protect_tenant_table('offer_letter');

GRANT SELECT, INSERT, UPDATE, DELETE ON hiring_decision, decision_vote, letter_template, offer_letter TO talenthub_app;

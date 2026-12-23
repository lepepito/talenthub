-- Abonnements (E5) : forfaits de l'éditeur, abonnement de chaque entreprise, quotas et factures.

-- Forfaits proposés. Une limite à NULL veut dire « illimité ».
CREATE TABLE plan (
    code                     varchar(20)   PRIMARY KEY,
    name                     varchar(60)   NOT NULL,
    max_active_offers        integer       CHECK (max_active_offers > 0),
    max_users                integer       CHECK (max_users > 0),
    max_monthly_applications integer       CHECK (max_monthly_applications > 0),
    monthly_price            numeric(10,2) NOT NULL CHECK (monthly_price >= 0), -- dirhams, hors taxes
    active                   boolean       NOT NULL DEFAULT true,
    position                 integer       NOT NULL,
    version                  bigint        NOT NULL DEFAULT 0
);

INSERT INTO plan (code, name, max_active_offers, max_users, max_monthly_applications, monthly_price, position)
VALUES ('ESSENTIEL', 'Essentiel', 5, 3, 200, 490, 1),
       ('CROISSANCE', 'Croissance', 20, 10, 1000, 1490, 2),
       ('ENTREPRISE', 'Entreprise', NULL, NULL, 10000, 4900, 3);

-- Un abonnement par entreprise cliente.
CREATE TABLE subscription (
    id                uuid         PRIMARY KEY,
    company_id        uuid         NOT NULL UNIQUE REFERENCES company (id),
    plan_code         varchar(20)  NOT NULL REFERENCES plan (code),
    status            varchar(10)  NOT NULL CHECK (status IN ('TRIAL', 'ACTIVE', 'SUSPENDED')),
    trial_ends_on     date,
    next_invoice_on   date,
    suspension_reason varchar(500),
    billing_name      varchar(160),
    billing_address   varchar(500),
    billing_tax_id    varchar(40),
    created_at        timestamptz  NOT NULL,
    version           bigint       NOT NULL
);

-- Alertes déjà envoyées : une seule par ressource, seuil et mois.
CREATE TABLE quota_alert (
    id         uuid        PRIMARY KEY,
    company_id uuid        NOT NULL REFERENCES company (id),
    metric     varchar(20) NOT NULL CHECK (metric IN ('OFFERS', 'USERS', 'APPLICATIONS', 'TRIAL')),
    level      integer     NOT NULL CHECK (level IN (80, 100)),
    period     varchar(7)  NOT NULL,
    created_at timestamptz NOT NULL,
    version    bigint      NOT NULL,
    UNIQUE (company_id, metric, level, period)
);

-- Numérotation continue des factures, sans trou : la ligne de l'année est verrouillée jusqu'au commit.
CREATE TABLE invoice_counter (
    year integer PRIMARY KEY,
    last integer NOT NULL
);

CREATE TABLE invoice (
    id                  uuid          PRIMARY KEY,
    company_id          uuid          NOT NULL REFERENCES company (id),
    number              varchar(20)   NOT NULL UNIQUE,
    plan_code           varchar(20)   NOT NULL,
    plan_name           varchar(60)   NOT NULL,
    period_start        date          NOT NULL,
    period_end          date          NOT NULL,
    amount_excl_tax     numeric(10,2) NOT NULL,
    tax_rate            numeric(4,2)  NOT NULL,
    tax_amount          numeric(10,2) NOT NULL,
    amount_incl_tax     numeric(10,2) NOT NULL,
    status              varchar(10)   NOT NULL CHECK (status IN ('ISSUED', 'PAID', 'CANCELLED')),
    issued_on           date          NOT NULL,
    due_on              date          NOT NULL,
    paid_on             date,
    payment_reference   varchar(120),
    cancellation_reason varchar(500),
    billing_name        varchar(160)  NOT NULL,
    billing_address     varchar(500),
    billing_tax_id      varchar(40),
    created_at          timestamptz   NOT NULL,
    version             bigint        NOT NULL
);
CREATE UNIQUE INDEX invoice_period ON invoice (company_id, period_start) WHERE status <> 'CANCELLED';
CREATE INDEX invoice_by_company ON invoice (company_id, period_start DESC);

-- Entreprises déjà inscrites : forfait Croissance, facturé à partir du mois prochain.
INSERT INTO subscription (id, company_id, plan_code, status, next_invoice_on, created_at, version)
SELECT gen_random_uuid(), id, 'CROISSANCE', 'ACTIVE', (date_trunc('month', now()) + interval '1 month')::date,
       now(), 0
FROM company
WHERE type <> 'PLATFORM';

-- La console de l'éditeur lit tous les abonnements : seule sa propre « entreprise » (PLATFORM) voit tout.
CREATE FUNCTION is_platform() RETURNS boolean
    LANGUAGE sql STABLE
    AS $$ SELECT EXISTS (SELECT 1 FROM company WHERE id = current_tenant() AND type = 'PLATFORM') $$;

CREATE PROCEDURE protect_billing_table(target regclass)
    LANGUAGE plpgsql AS $$
BEGIN
    EXECUTE format('ALTER TABLE %s ENABLE ROW LEVEL SECURITY', target);
    EXECUTE format('ALTER TABLE %s FORCE ROW LEVEL SECURITY', target);
    EXECUTE format('CREATE POLICY company_or_platform ON %s '
        || 'USING (company_id = current_tenant() OR is_platform()) '
        || 'WITH CHECK (company_id = current_tenant() OR is_platform())', target);
END $$;
CALL protect_billing_table('subscription');
CALL protect_billing_table('quota_alert');
CALL protect_billing_table('invoice');

GRANT SELECT, UPDATE ON plan TO talenthub_app;
GRANT SELECT, INSERT, UPDATE ON subscription, invoice, invoice_counter TO talenthub_app;
GRANT SELECT, INSERT ON quota_alert TO talenthub_app;

-- Volume de candidatures du mois, compté pour le quota.
CREATE INDEX application_by_date ON job_application (tenant_id, applied_at);

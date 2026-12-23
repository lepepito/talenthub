-- Tableaux de bord (E4) : historique des passages par étape et dépenses de recrutement.

-- Un passage = le temps qu'une candidature reste dans une étape. La base le tient elle-même à chaque
-- changement d'étape ou de statut, quel que soit le chemin : pipeline, règle automatique, refus,
-- désistement, réouverture, fusion ou effacement.
CREATE TABLE stage_visit (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id      uuid        NOT NULL REFERENCES company (id),
    application_id uuid        NOT NULL,
    -- Pas de clé étrangère : une étape retirée du pipeline reste dans l'historique.
    stage_id       uuid        NOT NULL,
    stage_kind     varchar(10) NOT NULL,
    entered_at     timestamptz NOT NULL,
    left_at        timestamptz,
    FOREIGN KEY (tenant_id, application_id) REFERENCES job_application (tenant_id, id) ON DELETE CASCADE
);
CREATE INDEX visit_by_application ON stage_visit (tenant_id, application_id);
CREATE INDEX visit_by_exit ON stage_visit (tenant_id, left_at);

CREATE FUNCTION record_stage_visit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.stage_id = OLD.stage_id AND NEW.status = OLD.status THEN
            RETURN NULL;
        END IF;
        UPDATE stage_visit SET left_at = NEW.updated_at
         WHERE tenant_id = NEW.tenant_id AND application_id = NEW.id AND left_at IS NULL;
    END IF;
    IF NEW.status IN ('ACTIVE', 'HIRED') THEN
        INSERT INTO stage_visit (tenant_id, application_id, stage_id, stage_kind, entered_at)
        SELECT NEW.tenant_id, NEW.id, s.id, s.kind, NEW.updated_at
          FROM pipeline_stage s WHERE s.tenant_id = NEW.tenant_id AND s.id = NEW.stage_id;
    END IF;
    RETURN NULL;
END $$;

-- Reprise des candidatures existantes : première étape puis étape actuelle (les étapes
-- intermédiaires d'avant cette version ne sont pas reconstituées).
ALTER TABLE job_application NO FORCE ROW LEVEL SECURITY;
ALTER TABLE pipeline_stage NO FORCE ROW LEVEL SECURITY;

INSERT INTO stage_visit (tenant_id, application_id, stage_id, stage_kind, entered_at, left_at)
SELECT a.tenant_id, a.id, first.id, first.kind, a.applied_at, a.stage_changed_at
  FROM job_application a
  JOIN LATERAL (SELECT s.id, s.kind FROM pipeline_stage s
                 WHERE s.tenant_id = a.tenant_id AND s.offer_id = a.offer_id
                 ORDER BY s.position LIMIT 1) first ON first.id <> a.stage_id
 WHERE a.status <> 'MERGED';

INSERT INTO stage_visit (tenant_id, application_id, stage_id, stage_kind, entered_at, left_at)
SELECT a.tenant_id, a.id, s.id, s.kind, a.stage_changed_at,
       CASE WHEN a.status IN ('ACTIVE', 'HIRED') THEN NULL ELSE a.updated_at END
  FROM job_application a
  JOIN pipeline_stage s ON s.tenant_id = a.tenant_id AND s.id = a.stage_id
 WHERE a.status <> 'MERGED';

ALTER TABLE job_application FORCE ROW LEVEL SECURITY;
ALTER TABLE pipeline_stage FORCE ROW LEVEL SECURITY;

CREATE TRIGGER stage_visit_history AFTER INSERT OR UPDATE OF stage_id, status ON job_application
    FOR EACH ROW EXECUTE FUNCTION record_stage_visit();
CALL protect_tenant_table('stage_visit');

-- Dépenses de recrutement (annonces, cabinets, cooptation…), pour le coût par embauche.
CREATE TABLE recruitment_expense (
    id         uuid PRIMARY KEY,
    tenant_id  uuid           NOT NULL REFERENCES company (id),
    offer_id   uuid,                                    -- vide : dépense commune à toutes les offres
    source     varchar(20) CHECK (source IN
        ('CAREER_SITE', 'MANUAL', 'REFERRAL', 'JOB_BOARD', 'SOCIAL_NETWORK', 'AGENCY')),
    label      varchar(120)   NOT NULL,
    amount     numeric(12, 2) NOT NULL CHECK (amount > 0), -- en dirhams
    spent_on   date           NOT NULL,
    created_by uuid           NOT NULL,
    created_at timestamptz    NOT NULL,
    version    bigint         NOT NULL,
    FOREIGN KEY (tenant_id, offer_id) REFERENCES offer (tenant_id, id) ON DELETE SET NULL (offer_id)
);
CREATE INDEX expense_by_date ON recruitment_expense (tenant_id, spent_on);
CALL protect_tenant_table('recruitment_expense');

GRANT SELECT, INSERT, UPDATE, DELETE ON stage_visit, recruitment_expense TO talenthub_app;

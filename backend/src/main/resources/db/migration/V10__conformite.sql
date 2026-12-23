-- Conservation et effacement des données personnelles (E2).

-- Une fiche effacée reste, sans identité : ses candidatures comptent toujours dans les statistiques.
ALTER TABLE candidate ADD COLUMN anonymized_at timestamptz;
CREATE INDEX candidate_retention ON candidate (tenant_id, last_activity_at)
    WHERE anonymized_at IS NULL AND merged_into IS NULL;

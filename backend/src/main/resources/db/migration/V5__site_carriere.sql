-- Site carrière de chaque entreprise : langues proposées, texte d'accueil traduit, logo (A3).

ALTER TABLE company
    ADD COLUMN career_locales      varchar(20),
    ADD COLUMN career_translations jsonb NOT NULL DEFAULT '{}',
    ADD COLUMN logo_key            varchar(200),
    ADD COLUMN logo_type           varchar(50);

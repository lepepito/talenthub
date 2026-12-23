# Jeu de démonstration

Deux entreprises fictives et un recrutement déjà en route, pour essayer la plateforme ou la montrer :

- **Atlas Numérique** (employeur) : quatre personnes, huit offres (publiées, close, brouillon en attente
  de validation), et un site carrière à ses couleurs : logo, présentation en français, anglais et arabe ;
- **Oasis Conseil RH** (cabinet) : trois offres, dont deux pour son client Atlas Numérique ;
- **56 candidatures** avec des CV variés (PDF, Word, scans ; français, anglais, arabe ; plusieurs
  mises en page), analysés et classés par la plateforme ;
- le pipeline avancé, des étiquettes et un vivier, une grille d'évaluation remplie, un entretien proposé,
  une décision d'équipe en cours, un test en ligne envoyé, des dépenses pour les tableaux de bord et un
  profil en attente de l'accord de la personne avant d'être transmis au client.

## Charger

Sur une plateforme vide (Node 22 ou plus récent) :

```bash
docker compose up --build --detach --wait
node data/demo/charger.mjs
```

Le chargeur n'utilise que l'API publique, comme de vrais utilisateurs ; il affiche les comptes créés à
la fin. Mot de passe : `demo-talenthub-2026` sur un poste local ; ailleurs, `DEMO_PASSWORD` est
obligatoire et `API_URL` désigne la plateforme. Les e-mails partent vers des adresses `@example.com`,
réservées aux exemples : en local, ils sont visibles dans Mailpit (<http://localhost:8025>), avec les
liens que recevrait un candidat.

Pour recharger plusieurs fois dans l'heure, lancez la plateforme avec `RATE_LIMIT_ENABLED=false`
(sinon l'inscription est limitée à cinq comptes par heure et par adresse).

## Fichiers

- `scenario.json` : entreprises, équipes, offres, et quels profils postulent à quoi ;
- `candidats.json` et `cv/` : les personnes et leurs CV, fictifs, produits par le même générateur que le
  [jeu annoté](../../docs/pertinence/rapport.md). Pour les regénérer (graine fixe) :
  `cd backend && mvn test -Dtest=DemoCvExport`.

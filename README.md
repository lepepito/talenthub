# TalentHub

Projet **Java EE** (aujourd'hui Jakarta EE) réalisé avec le framework Spring Boot, qui s'appuie sur JPA,
Bean Validation et les servlets.

Plateforme de recrutement multi-entreprises (SaaS) : offres et site carrière, classement expliqué des
CV, entretiens, évaluations et conformité. Java 25 et Spring Boot 4.1 côté serveur, React 18 et
TypeScript côté interface, PostgreSQL 15 et Redis.

![Le pipeline d'une offre : les candidatures par étape, triées par adéquation au poste](docs/captures/pipeline.png)

| Le score, expliqué critère par critère | La recherche dans le texte des CV |
|:---|:---|
| ![Détail du score d'une candidate](docs/captures/score.png) | ![Recherche « spring boot » avec filtres](docs/captures/recherche.png) |
| **Le site carrière aux couleurs de l'entreprise** | **Le candidat choisit son créneau d'entretien** |
| ![Site carrière d'Atlas Numérique](docs/captures/site-carriere.png) | ![Choix d'un créneau côté candidat](docs/captures/entretien.png) |

## Démarrer

Avec Docker :

```bash
docker compose up --build
```

- Espace recruteur : <http://localhost:3000> (créer l'espace d'une entreprise pour commencer)
- Site carrière d'une entreprise : `http://localhost:3001/<nom-de-l-entreprise>`, par exemple
  <http://localhost:3001/atlas-numerique>
- Documentation de l'API : <http://localhost:8080/swagger-ui.html>
- E-mails envoyés par la plateforme (boîte de test Mailpit) : <http://localhost:8025>
- Agendas de démonstration (Radicale, serveur CalDAV) : <http://localhost:5232>

L'antivirus ClamAV est facultatif (environ 1,5 Go de mémoire) :
`ANTIVIRUS_MODE=clamav docker compose --profile antivirus up`. Sans lui, un contrôle minimal
refuse les exécutables et le fichier de test EICAR.

Pour découvrir la plateforme avec des données déjà en place (deux entreprises, onze offres, 56 CV
classés), chargez le [jeu de démonstration](data/demo/README.md) : `node data/demo/charger.mjs`.

## Documentation

| Document | Contenu |
| --- | --- |
| [Exigences](docs/exigences.md) | Chaque exigence du cahier des charges, sa réalisation et ses tests |
| [Architecture](docs/architecture.md) | Vue d'ensemble, modules, isolation, file de tâches, sécurité, choix et limites |
| [Score](docs/score.md) | Comment le classement est calculé, et sa pertinence mesurée |
| [Exploitation](docs/exploitation.md) | Environnements, déploiement, sauvegardes, surveillance, dimensionnement |
| [Tests de charge](load/README.md) | Recherche sur 5 millions de candidatures, pointe de 3 000 candidatures par minute |
| [Conservation des données](docs/conservation.md) | Durées, purge, export et droits des candidats |

Les fonctionnalités sont détaillées plus bas, chacune avec son document.

## Entretiens et agendas

Chaque intervenant relie son agenda dans « Mon agenda ». TalentHub y lit ses disponibilités, y
inscrit les entretiens confirmés et signale tout changement fait directement dans l'agenda
(déplacement, suppression, nouveau rendez-vous au même moment).

Pour essayer avec le serveur de démonstration : adresse `http://radicale:5232/` avec Docker
(`http://localhost:5232/` en développement, avec `CALENDAR_ALLOW_PRIVATE_HOSTS=true`), comptes
`yasmine`, `omar`, `lina` ou `karim`, mot de passe `agenda-demo`. Les mêmes comptes ouvrent
<http://localhost:5232> pour créer des rendez-vous et observer la synchronisation.

Fonctionne avec tout serveur CalDAV à mot de passe ou mot de passe d'application (Nextcloud,
Zimbra, Fastmail…). Google Agenda et Microsoft 365 exigent OAuth et ne sont pas pris en charge.

Le Maroc est revenu à l'heure UTC+0 le 20 septembre 2026 : la machine qui exécute l'application
doit avoir la base des fuseaux horaires 2026c ou plus récente (JDK 25.0.5 ou mise à jour `tzdata`).

## Validation des offres

Chaque entreprise peut exiger qu'une offre soit validée (budget, direction…) avant sa publication, en
une à cinq étapes. Voir [docs/validation-offres.md](docs/validation-offres.md).

## Doublons de candidats

Les profils d'une même personne sont signalés, fusionnés à la demande du recruteur, et la fusion
s'annule sans perdre ce qui a été fait depuis : [docs/doublons.md](docs/doublons.md).

## Cabinets de recrutement

Un cabinet rattache ses offres à ses clients et peut leur proposer une personne, seulement avec son
accord : elle voit ce qui serait transmis, et peut reprendre son accord, ce qui efface la copie chez le
client. Voir [docs/partage.md](docs/partage.md).

## Diffusion des offres

Les offres ouvertes sont publiées en flux XML et JSON pour les sites d'emploi, chaque canal est reconnu
par sa source, et des partenaires envoient des candidatures avec une clé d'API :
[docs/diffusion.md](docs/diffusion.md).

## Espace candidat

Sur le site carrière, « Mon espace » : connexion par un lien envoyé par e-mail (aucun mot de passe),
suivi des candidatures, profil, CV réutilisé pour postuler, messages avec l'équipe de recrutement et
demandes de copie ou de suppression des données. En développement, le lien arrive dans Mailpit.

Côté recruteur, un message non lu est signalé sur la carte et dans la fiche du candidat.

## Recherche

La base de candidats est indexée par Elasticsearch, un index par entreprise :
[docs/recherche.md](docs/recherche.md). Le moteur demande environ 1 Go de mémoire.

## Travail en équipe et viviers

Sur chaque candidature, des notes internes avec mentions « @ » (un e-mail prévient la personne) et
pièces jointes. Les candidats qui l'acceptent peuvent être gardés dans des viviers, avec des
étiquettes et des relances datées. Les actions groupées (message, étiquettes, vivier, refus)
s'appliquent à une sélection sur le pipeline ou dans la base de candidats.

## Évaluations

Grilles pondérées par étape et avis indépendants, masqués tant qu'on n'a pas donné le sien :
[docs/evaluations.md](docs/evaluations.md).

## Tests en ligne

Questionnaires à durée limitée (choix, code, questions ouvertes), envoyés par une étape du pipeline ou
depuis la fiche, corrigés automatiquement ou par l'équipe : [docs/tests-en-ligne.md](docs/tests-en-ligne.md).

## Décision et lettre d'offre

Avis de l'équipe puis décision, lettre remplie depuis un modèle en trois langues, envoyée en PDF et
signée en ligne par le candidat avec un code à usage unique : [docs/embauche.md](docs/embauche.md).

## Tableaux de bord

Délais, parcours des candidatures, sources, coûts et charge de l'équipe :
[docs/pilotage.md](docs/pilotage.md).

## Équité

Les critères sensibles sont refusés dans les offres, le score ne lit rien de personnel, et un
rapport par groupe (avec un questionnaire facultatif) permet de vérifier la répartition des scores :
[docs/equite.md](docs/equite.md).

## Abonnements et console d'administration

Forfaits avec quotas et alertes, factures mensuelles, console de l'éditeur et accès de support tracé
en lecture seule : [docs/abonnements.md](docs/abonnements.md). Pour créer le compte de l'éditeur,
renseigner `PLATFORM_ADMIN_EMAIL` et `PLATFORM_ADMIN_PASSWORD` (dans `.env` avec Docker).

## Données personnelles

Durée de conservation, purge, export et droits des candidats : [docs/conservation.md](docs/conservation.md).

## Développer

Prérequis : JDK 25, Maven 3.9, Node 22, Docker, et Tesseract avec le français, l'anglais et
l'arabe (`apt-get install tesseract-ocr tesseract-ocr-fra tesseract-ocr-eng tesseract-ocr-ara`)
pour lire les CV scannés ou photographiés.

```bash
docker compose up -d postgres redis storage mailpit elasticsearch   # base, Redis, fichiers, e-mails, recherche
cd backend && mvn spring-boot:run     # API sur http://localhost:8080
cd frontend && npm install && npm run dev   # espace recruteur sur http://localhost:5173
cd frontend && npm run dev:careers          # site carrière sur http://localhost:3001
```

## Tests

```bash
cd backend && mvn verify     # unitaires, intégration (conteneurs), isolation, architecture
cd frontend && npm test && npm run typecheck && npm run lint
```

### De bout en bout et accessibilité

Des parcours joués dans un vrai navigateur (Playwright), avec un contrôle WCAG 2.1 AA (axe) du site
carrière et de l'espace recruteur, sur la plateforme démarrée par Docker :

```bash
RATE_LIMIT_ENABLED=false docker compose up --build --detach --wait
cd e2e && npm ci && npx playwright install chromium && npm test
```

Contre les serveurs de développement : `RECRUITER_URL=http://localhost:5173 npm test`.

### Pertinence du classement

La recette « 500 CV annotés analysés et classés en moins de 10 minutes » est un test à part :

```bash
cd backend && mvn verify -Ppertinence
```

Il génère 500 CV fictifs (PDF, Word, images ; français, anglais, arabe), les envoie par l'API
publique, chronomètre, puis compare le classement à des étiquettes posées selon une grille de
recruteur indépendante du score. Le dernier rapport, les étiquettes et des CV d'exemple sont dans
[`docs/pertinence/`](docs/pertinence/rapport.md).

### Charge

Objectifs de performance du cahier des charges vérifiés avec Gatling : [load/README.md](load/README.md).

## Intégration et déploiement

À chaque envoi, GitHub Actions vérifie le code, joue les tests, construit les images et essaie la
configuration des serveurs ; une réussite sur `main` déploie la recette, la production se déclenche à la
main. Mise en place des serveurs : [docs/exploitation.md](docs/exploitation.md).

## Organisation

| Dossier | Contenu |
| --- | --- |
| `backend/` | API et worker Spring Boot (mêmes sources), un module par domaine métier |
| `frontend/apps/recruiter/` | Espace recruteur (React), français, arabe (droite à gauche) et anglais |
| `frontend/apps/careers/` | Site carrière et suivi des candidatures, rendus côté serveur (SEO, téléphone) |
| `e2e/` | Tests de bout en bout et d'accessibilité (Playwright, axe) |
| `data/demo/` | Jeu de démonstration (offres, CV variés, candidatures) et son chargeur |
| `load/` | Tests de charge (Gatling) et générateur de 5 millions de candidatures fictives |
| `deploy/` | Recette et production : surcouche Docker Compose, proxy HTTPS, script de déploiement |
| `docs/` | Architecture, score, exploitation et un document par fonctionnalité |
| `infra/` | Initialisation de la base de données, serveur d'agendas de démonstration |

## Isolation entre entreprises

La règle la plus importante du cahier des charges est appliquée trois fois : filtre Hibernate
(`@TenantId`), sécurité au niveau des lignes dans PostgreSQL (RLS, avec un compte applicatif qui
ne peut pas la contourner) et clés étrangères composées. Le test `TenantIsolationIT` appelle chaque
route de l'API avec le jeton d'une autre entreprise et échoue si une route n'a pas de scénario.

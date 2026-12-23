# TalentHub

Plateforme de recrutement multi-entreprises (SaaS) : Java 25 et Spring Boot 4.1 côté serveur,
React 18 et TypeScript côté interface, PostgreSQL 15 et Redis.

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

L'antivirus ClamAV est facultatif (environ 1,5 Go de mémoire) :
`ANTIVIRUS_MODE=clamav docker compose --profile antivirus up`. Sans lui, un contrôle minimal
refuse les exécutables et le fichier de test EICAR.

## Développer

Prérequis : JDK 25, Maven 3.9, Node 22, Docker, et Tesseract avec le français, l'anglais et
l'arabe (`apt-get install tesseract-ocr tesseract-ocr-fra tesseract-ocr-eng tesseract-ocr-ara`)
pour lire les CV scannés ou photographiés.

```bash
docker compose up -d postgres redis storage mailpit   # base, Redis, fichiers, e-mails
cd backend && mvn spring-boot:run     # API sur http://localhost:8080
cd frontend && npm install && npm run dev   # espace recruteur sur http://localhost:5173
cd frontend && npm run dev:careers          # site carrière sur http://localhost:3001
```

## Tests

```bash
cd backend && mvn verify     # unitaires, intégration (conteneurs), isolation, architecture
cd frontend && npm test && npm run typecheck && npm run lint
```

### Pertinence du classement

La recette « 500 CV annotés analysés et classés en moins de 10 minutes » est un test à part :

```bash
cd backend && mvn verify -Ppertinence
```

Il génère 500 CV fictifs (PDF, Word, images ; français, anglais, arabe), les envoie par l'API
publique, chronomètre, puis compare le classement à des étiquettes posées selon une grille de
recruteur indépendante du score. Le dernier rapport, les étiquettes et des CV d'exemple sont dans
[`docs/pertinence/`](docs/pertinence/rapport.md).

## Organisation

| Dossier | Contenu |
| --- | --- |
| `backend/` | API et worker Spring Boot (mêmes sources), un module par domaine métier |
| `frontend/apps/recruiter/` | Espace recruteur (React), français, arabe (droite à gauche) et anglais |
| `frontend/apps/careers/` | Site carrière et suivi des candidatures, rendus côté serveur (SEO, téléphone) |
| `docs/` | Rapport de pertinence, jeu annoté |
| `infra/` | Initialisation de la base de données |

## Isolation entre entreprises

La règle la plus importante du cahier des charges est appliquée trois fois : filtre Hibernate
(`@TenantId`), sécurité au niveau des lignes dans PostgreSQL (RLS, avec un compte applicatif qui
ne peut pas la contourner) et clés étrangères composées. Le test `TenantIsolationIT` appelle chaque
route de l'API avec le jeton d'une autre entreprise et échoue si une route n'a pas de scénario.

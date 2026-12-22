# TalentHub

Plateforme de recrutement multi-entreprises (SaaS) : Java 25 et Spring Boot 4.1 côté serveur,
React 18 et TypeScript côté interface, PostgreSQL 15 et Redis.

## Démarrer

Avec Docker :

```bash
docker compose up --build
```

- Interface : <http://localhost:3000> (créer l'espace d'une entreprise pour commencer)
- Documentation de l'API : <http://localhost:8080/swagger-ui.html>

## Développer

Prérequis : JDK 25, Maven 3.9, Node 22, Docker.

```bash
docker compose up -d postgres redis   # base de données et Redis
cd backend && mvn spring-boot:run     # API sur http://localhost:8080
cd frontend && npm install && npm run dev   # interface sur http://localhost:5173
```

## Tests

```bash
cd backend && mvn verify     # unitaires, intégration (conteneurs), isolation, architecture
cd frontend && npm test && npm run typecheck && npm run lint
```

## Organisation

| Dossier | Contenu |
| --- | --- |
| `backend/` | API Spring Boot, un module par domaine métier (`identity`, `compliance`, …) |
| `frontend/apps/recruiter/` | Espace recruteur (React), français, arabe (droite à gauche) et anglais |
| `infra/` | Initialisation de la base de données |

## Isolation entre entreprises

La règle la plus importante du cahier des charges est appliquée trois fois : filtre Hibernate
(`@TenantId`), sécurité au niveau des lignes dans PostgreSQL (RLS, avec un compte applicatif qui
ne peut pas la contourner) et clés étrangères composées. Le test `TenantIsolationIT` appelle chaque
route de l'API avec le jeton d'une autre entreprise et échoue si une route n'a pas de scénario.

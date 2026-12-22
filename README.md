# TalentHub

Plateforme de recrutement multi-entreprises (SaaS) — Java 25 / Spring Boot 4.1 côté serveur,
React côté interface.

## Lancer le backend en développement

Prérequis : JDK 25, Maven 3.9, PostgreSQL 15 et Redis (les tests, eux, n'ont besoin que de Docker).

```bash
cd backend
mvn verify          # tests unitaires et d'intégration (conteneurs PostgreSQL et Redis)
mvn spring-boot:run # API sur http://localhost:8080, documentation sur /swagger-ui.html
```

La mise en route complète avec Docker Compose arrive avec l'interface.

## Isolation entre entreprises

La règle la plus importante du cahier des charges est appliquée trois fois : filtre Hibernate
(`@TenantId`), sécurité au niveau des lignes dans PostgreSQL (RLS), clés étrangères composées.
`TenantIsolationIT` appelle chaque route de l'API avec le jeton d'une autre entreprise et échoue
si une route n'a pas de scénario.

# Architecture

## Vue d'ensemble

```mermaid
flowchart LR
    recruteur([Recruteur]) -->|HTTPS| proxy[Proxy Caddy]
    candidat([Candidat]) -->|HTTPS| proxy
    partenaire([Site emploi partenaire]) -->|clé d'API| proxy
    proxy --> web[Espace recruteur<br/>React, servi par nginx]
    proxy --> careers[Site carrière<br/>rendu serveur, Node]
    proxy --> api[API<br/>Spring Boot]
    careers --> api
    api --> pg[(PostgreSQL 15)]
    api --> redis[(Redis)]
    api --> es[(Elasticsearch)]
    api --> s3[(Stockage S3)]
    worker[Worker<br/>Spring Boot] --> pg
    worker --> redis
    worker --> es
    worker --> s3
    worker --> smtp[Serveur e-mail]
    worker --> caldav[Agendas CalDAV]
```

L'API et le worker sont **une seule application** Spring Boot (Java 25) démarrée avec deux profils :
`api` répond aux requêtes, `worker` fait le travail lent (lecture des CV, score, indexation, e-mails,
agendas, purges). Les deux sont sans état et se multiplient au besoin.

## Organisation du code

Un **monolithe modulaire** (Spring Modulith) : un paquet par domaine métier, avec ses interfaces
publiques à la racine et son implémentation dans `domain/` et `web/`. Un test (`ModularityTest`)
échoue si un module en utilise un autre par la bande.

| Domaine | Modules |
|---|---|
| Comptes et entreprises | `identity`, `billing` |
| Offres et candidatures | `offers`, `applications`, `candidates`, `portal` |
| Classement | `parsing`, `matching`, `search`, `talent` |
| Sélection | `interviews`, `evaluations`, `assessments`, `hiring` |
| Communication | `messaging`, `collaboration`, `sharing` |
| Conformité et pilotage | `compliance`, `reporting` |
| Socle | `shared` (isolation, tâches de fond, stockage, chiffrement, audit, limites de débit) |

Les modules communiquent par des interfaces (`Applications`, `Candidates`, `OfferCatalog`…) et des
événements (`ApplicationReceived`, `CvAnalyzed`, `CandidatesMerged`…), ce qui permettrait d'en sortir
un en service séparé sans réécrire les autres.

## Isolation entre entreprises

Trois barrières indépendantes :

1. **La base** : sécurité par ligne PostgreSQL (`FORCE ROW LEVEL SECURITY`) sur chaque table métier.
   L'application se connecte avec un rôle qui n'est pas propriétaire et ne peut pas la contourner ;
   une requête sans entreprise ne voit rien.
2. **L'application** : l'entreprise vient du jeton de la session (jamais d'un paramètre), et chaque
   tâche de fond porte son entreprise.
3. **Les index, fichiers et caches** : un index de recherche par entreprise, dont le nom est calculé
   côté serveur ; les fichiers sont lus uniquement après une requête soumise à la sécurité par ligne ;
   le cache Redis a une clé par entreprise et ne contient que des offres publiques.

Des tests d'intégration vérifient qu'une entreprise ne peut ni lire ni modifier les données d'une autre.
Les clés étrangères incluent l'entreprise : une ligne ne peut pas pointer vers celle d'une autre.

## Traitements de fond

Chaque tâche est d'abord écrite dans la table `background_job`, **dans la même transaction** que le
changement qui la demande, puis signalée par Redis pour être prise aussitôt. Un worker la réserve par
une mise à jour atomique, la réessaie avec un délai croissant en cas d'échec et reprend les tâches d'un
worker disparu. Redis peut être perdu sans perdre de travail.

Les traitements planifiés (purge des données, clôture des offres, rappels, factures, agendas) prennent
d'abord un verrou dans Redis (ShedLock) : avec plusieurs workers, un seul les exécute à la fois.

Redis sert aussi de cache à la liste publique des offres de chaque entreprise (clé par entreprise, une
minute au plus, vidée dès qu'une offre change). S'il est indisponible, la liste est lue dans la base.

## Parcours d'une candidature

1. Le formulaire du site carrière (ou un partenaire) envoie les champs et le CV.
2. L'API contrôle le fichier (type réel, antivirus), le chiffre et le range, crée le candidat et la
   candidature, puis répond immédiatement.
3. Le worker envoie l'accusé de réception, lit le CV (texte ou reconnaissance optique), en tire
   compétences, expérience, diplôme et langues, calcule le [score](score.md), détecte les doublons et
   met à jour l'index de recherche.

## Données et sécurité

- **Fichiers** chiffrés (AES-256-GCM) avant d'être envoyés au stockage S3 ; liens de téléchargement
  signés et temporaires.
- **Sessions** : jeton d'accès de 15 minutes, jeton de rafraîchissement en cookie `HttpOnly`,
  `SameSite=Strict`, renouvelé à chaque usage (la réutilisation d'un ancien jeton coupe la session).
- **Rôles** : administrateur d'entreprise, recruteur, responsable de recrutement, administrateur du
  service.
- **Audit** : journal en ajout seul (l'application n'a pas le droit de le modifier).
- **Limites de débit** sur la connexion, l'inscription, les candidatures et l'API partenaire.
- **RGPD / loi 09-08** : consentements, export et effacement, purge automatique
  ([conservation](conservation.md)).

## Choix principaux

| Choix | Raison |
|---|---|
| Monolithe modulaire plutôt que microservices | équipe de trois personnes ; les frontières restent vérifiées |
| Sécurité par ligne plutôt qu'un schéma par entreprise | une seule migration, isolation garantie par la base |
| Elasticsearch plutôt que la recherche PostgreSQL | français, anglais et arabe, facettes, surlignage, volume |
| Score par règles plutôt qu'apprentissage | explicable au candidat et au recruteur, pas de biais appris |
| Site carrière rendu côté serveur | référencement des offres et rapidité sur mobile |

## Limites connues

- Les comptes Google Agenda et Microsoft 365 (OAuth) ne sont pas pris en charge : seulement CalDAV.
- La publication vers les sites d'emploi se fait par flux (voir [diffusion](diffusion.md)), sans accord
  commercial avec ces sites.

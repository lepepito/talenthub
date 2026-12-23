# Tests de charge

Vérifie les objectifs de performance du cahier des charges avec [Gatling](https://gatling.io) et des
données fictives.

## Résultats

| Objectif du cahier des charges | Mesuré | Atteint |
|---|---|---|
| Recherche dans 5 millions de candidatures en moins de 800 ms | 95 % en moins de 530 ms, la plus lente en 707 ms | oui |
| Analyse d'un CV en moins de 10 s | CV lu et noté 0,4 s après l'envoi | oui ¹ |
| Classement de 500 candidatures en moins de 10 minutes | 1 908 candidatures reclassées en 8 s | oui |
| Pointes de 3 000 candidatures par minute | 3 510 candidatures en 80 s, aucune refusée ni perdue | oui |

¹ Au sommet d'une pointe, les CV attendent leur tour : 43 s au plus entre l'envoi et la note.

## Conditions de mesure

Une seule petite machine : 2 cœurs (Intel Xeon 2,1 GHz) et 8 Go de mémoire. Tout tourne dessus, y compris
l'outil qui envoie la charge : l'application (API et tâches de fond), PostgreSQL 15 (réglages par défaut),
Elasticsearch 9.4 (512 Mo de mémoire), SeaweedFS, Redis et la boîte e-mail de test. Des serveurs séparés
répondraient plus vite.

Base de recherche : 5 000 000 de candidatures d'une même entreprise (16 métiers, villes marocaines, CV en
français, anglais et arabe). Index de 6,7 Go, base PostgreSQL de 6,8 Go.

## Recherche

3 recherches par seconde pendant 3 minutes, soit 540 requêtes, sans aucune erreur. Deux passages à blanc
avant la mesure, comme sur un serveur déjà en service.

| Type de recherche | Moitié des cas | 95 % des cas |
|---|---|---|
| Sans critère | 33 ms | 58 ms |
| Un mot (`java`, `comptable`, `مهندس`) | 155 ms | 619 ms |
| Plusieurs mots (`java spring docker`) | 244 ms | 291 ms |
| Expression et exclusion (`"spring boot" -php`) | 459 ms | 553 ms |
| Nom (`Salma Bennani`) | 62 ms | 163 ms |
| Filtres (compétence, ville, expérience) | 86 ms | 161 ms |
| Page suivante | 241 ms | 291 ms |
| Ensemble | 157 ms | 530 ms |

Ce test a révélé un défaut, corrigé depuis : la liste sans aucun critère prenait 1,1 s. Les compteurs des
filtres étaient calculés derrière un filtre vide, qui obligeait le moteur à parcourir les 5 millions de
fiches. Sans lui, elle répond en moins de 0,1 s.

## Pointe de candidatures

Montée à 50 candidatures par seconde en 20 s, puis 60 s à ce rythme, chacune avec un CV en PDF.

| | Serveur en service | Juste après un démarrage |
|---|---|---|
| Envoi, moitié des cas | 88 ms | 2,6 s |
| Envoi, 95 % des cas | 183 ms | 7,7 s |
| Erreurs | 0 | 0 |
| Tout analysé et noté, depuis le début de la pointe | 140 s | 202 s |

Juste après un démarrage, Java optimise encore son code : les envois patientent pendant la première minute,
sans qu'aucun se perde.

## Relancer les tests

Sur un environnement de test seulement, car les limites de débit doivent être coupées. Java 21 ou plus.

```bash
RATE_LIMIT_ENABLED=false docker compose up -d --build
cd load
# Remplit la base et l'index : plus d'une heure sur une petite machine pour 5 millions.
mvn -q test-compile exec:java -Dcandidates=5000000
mvn -q test-compile gatling:test -Dgatling.simulationClass=ma.talenthub.charge.SearchSimulation
mvn -q test-compile gatling:test -Dgatling.simulationClass=ma.talenthub.charge.ApplicationPeakSimulation
```

- `-Dfrom=N` reprend un remplissage interrompu à partir de la candidature N.
- `-Drate` et `-Dduration` règlent la recherche ; `-Dpeak` et `-Dduration`, la pointe.
- Les adresses se changent par les variables `API_URL`, `SEARCH_URL` et `DB_URL` (voir `Config.java`).
- Les rapports détaillés sont écrits dans `target/gatling/`.

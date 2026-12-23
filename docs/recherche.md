# Recherche dans la base de candidats

La page « Candidats » cherche en texte libre dans les CV, les lettres, les fiches et les étiquettes,
et filtre par vivier, étiquette, compétence, ville, expérience, disponibilité, diplôme et langue. Elle
permet aussi d'étiqueter plusieurs personnes à la fois ou de les ajouter à un vivier. Elle est réservée aux
administrateurs et aux recruteurs : les responsables de recrutement ne voient que leurs offres.

## Fonctionnement

- **Un index Elasticsearch par entreprise** (`talenthub-candidats-v2-<identifiant>`). Le nom est
  calculé à partir de l'entreprise de la session, jamais d'un paramètre de la requête. Les fiches
  trouvées sont relues en base avant d'être renvoyées : une personne effacée disparaît tout de suite.
- **Indexation en tâche de fond** (file de tâches du `worker`) après chaque candidature, lecture de
  CV, correction, changement d'étiquettes ou de viviers, fusion de doublons ou effacement. La version d'un document est l'instant de
  lecture des données : deux tâches qui se croisent ne remettent pas une ancienne version.
- **Langues** : français, anglais et arabe (racines des mots, élision, accents), noms techniques
  comme `C++`, `C#` ou `.NET`, et familles de métiers (« développement » trouve « développeur »).
- **Ce qui ne se cherche pas** : le titre de l'offre (sinon tous les postulants à « Développeur
  Java » répondraient à « java ») et les réponses « oui/non » ou chiffrées.

## Exploitation

- Au démarrage, le `worker` remplit les index manquants (et réessaie toutes les 5 minutes si le
  moteur est injoignable).
- En cas de doute, un administrateur reconstruit l'index de son entreprise :
  `POST /api/v1/search/reindex`. La recherche est incomplète pendant la reconstruction.
- Un changement de structure d'index incrémente la version dans `CandidateIndex` : le nouvel index
  est créé et rempli au démarrage.
- **En production**, activer la sécurité d'Elasticsearch (TLS et compte dédié, via `SEARCH_URL`,
  `SEARCH_USERNAME`, `SEARCH_PASSWORD`) et ne pas exposer son port. La configuration Docker
  Compose du dépôt la désactive pour le développement.

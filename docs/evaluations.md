# Évaluations

Chaque étape d'une offre a sa grille : de 1 à 10 critères, chacun avec un poids de 1 à 5. Les
évaluateurs notent chaque critère de 1 à 4, donnent un avis global et, s'ils le souhaitent, un
commentaire. Tant qu'une étape n'a pas de grille, une grille par défaut s'applique, dans la langue de
l'entreprise. Un avis envoyé garde les libellés et les poids du moment : modifier la grille ne change
pas les avis déjà donnés.

## Indépendance des avis

Les avis des autres ne sont visibles qu'après avoir envoyé le sien. La règle est appliquée par
l'API : avant ce moment, la réponse ne contient ni les notes ni les commentaires des autres.

| Qui | Ce qu'il voit |
| --- | --- |
| Attendu (participant à un entretien de l'étape, ou avis demandé) | Qui a répondu ; les avis après avoir envoyé le sien |
| Administrateur, recruteur ou responsable de l'offre, non attendu | La même chose ; il peut aussi afficher les avis sans en donner un (action journalisée, après laquelle il ne peut plus en donner) |
| Sollicité sans accès à l'offre | Seulement les étapes où son avis est attendu, sans le dossier du candidat |

Un avis envoyé ne se modifie plus. Les administrateurs et les recruteurs demandent un avis ; la
personne reçoit un e-mail et retrouve ses évaluations à faire dans « Mes avis ».

La note d'un avis est la moyenne des critères notés, pondérée par leurs poids ; la note de l'étape
est la moyenne des avis envoyés.

## Données personnelles

L'export d'un candidat contient les avis envoyés, sans le nom des évaluateurs. L'effacement supprime
les brouillons et les textes libres ; les notes chiffrées restent pour les statistiques.

# Tests en ligne

Un test regroupe jusqu'à 50 questions de quatre types : choix unique, choix multiple, code et
question ouverte. Il a une durée (1 à 240 minutes), une langue et, au choix, un seuil de réussite en
pourcentage. La bibliothèque est dans « Modèles », onglet « Tests en ligne ».

## Envoi

- **Automatique** : une étape de type « Test » peut désigner un test. Toute candidature qui y arrive le
  reçoit par e-mail (une seule fois par test).
- **À la main** : depuis la fiche, onglet « Avis ». On choisit le délai pour commencer (1 à 30 jours,
  7 par défaut) et, pour un candidat qui a besoin d'un aménagement, du temps supplémentaire (25, 50 ou
  100 %).

Dans l'historique des messages, le lien personnel est masqué : l'équipe ne peut pas passer le test à la
place du candidat. Le test envoyé garde une copie de son contenu : le modifier ou le retirer ensuite ne change rien aux
envois déjà faits. Retirer un test de la bibliothèque le détache aussi des étapes qui l'envoyaient.

## Passage

Le candidat ouvre son lien personnel, lit les consignes puis démarre. Le compte à rebours est tenu par
le serveur : recharger la page ou changer d'appareil ne le relance pas. Les réponses sont
enregistrées au fil de la saisie. À l'échéance, la copie est remise avec ce qui a été enregistré, avec
30 secondes de tolérance pour la dernière sauvegarde. Une candidature refusée ou retirée ferme le
lien.

Le candidat ne voit pas sa note : l'entreprise lui répond.

## Correction

| Question | Note |
| --- | --- |
| Choix unique | Tous les points si la bonne réponse est cochée, sinon zéro |
| Choix multiple | Chaque bonne case cochée rapporte sa part, chaque mauvaise la retire ; jamais sous zéro |
| Code, question ouverte | Par l'équipe ; une réponse vide vaut zéro |

La note finale est le pourcentage des points obtenus, arrondi à l'entier. Si tout peut être noté
automatiquement, la copie est corrigée dès la remise. Sinon elle apparaît dans « Copies à corriger »
sur l'accueil, et la personne qui a envoyé le test (à défaut le recruteur puis le responsable de
l'offre) reçoit un e-mail. Toute personne qui voit la candidature peut corriger, et une note se modifie
ensuite.

Le code du candidat n'est **jamais exécuté** : l'équipe le lit. Exécuter du code inconnu demanderait
un bac à sable isolé, hors du périmètre de cette version.

Quand la note atteint le seuil et que l'étape le prévoit, la candidature passe à l'étape suivante
d'elle-même (si elle est toujours à l'étape du test) et le candidat est prévenu comme pour tout
avancement.

## Données personnelles

L'export d'un candidat contient ses tests et ses réponses. L'effacement supprime les réponses et les
commentaires de correction ; les notes chiffrées restent pour les statistiques.

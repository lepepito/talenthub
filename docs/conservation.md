# Données des candidats : conservation et droits

## Durée

Chaque entreprise règle la sienne (1 à 60 mois, 24 par défaut). Elle est annoncée au candidat au
moment où il postule et sur sa page de suivi.

Le délai repart à chaque activité : nouvelle candidature, changement d'étape, décision, entretien
prévu ou tenu, et accord donné pour le vivier (c'est pour garder le profil plus longtemps qu'on le
demande ; un accord retiré ne compte plus). Les messages envoyés par l'entreprise et les notes de
l'équipe ne comptent pas.

## Ce qui se passe à l'échéance

La purge tourne chaque nuit (processus `worker`). L'administrateur voit les échéances du mois à
venir dans « Entreprise » et peut la lancer à la main.

| Supprimé | Conservé, sans identité |
|---|---|
| CV, documents et leur analyse | La candidature : offre, étapes, dates, statut, source |
| Nom, e-mail, téléphone, ville | Le score et le motif de refus normalisé |
| Réponses, lettre, prétentions, commentaires | Le journal d'audit (identifiants seulement) |
| Messages, textes des entretiens, événements d'agenda | L'historique des consentements : finalité, version du texte, dates |
| Lettres d'offre, copies signées, commentaires des décisions | Les dates et l'issue des décisions et des lettres |
| Détail du score, adresse réseau du consentement | |
| Notes d'équipe et pièces jointes, étiquettes, viviers, relances | |
| Réponses aux tests, commentaires de correction | Les tests passés : dates, état, note chiffrée |
| Réponses au questionnaire d'équité | |
| Journal des fusions de doublons (anciennes valeurs) | La date de la fusion |
| Mot du cabinet et CV choisi pour un client, profils reçus d'un cabinet | La demande de partage : client ou cabinet, dates, réponse |

Les statistiques ne changent pas : un test rejoue la purge à une date simulée et compare les
compteurs avant et après (`PrivacyIT`).

## Demandes du candidat

Depuis sa page de suivi ou son espace, il peut :

- donner ou retirer son accord pour le vivier, immédiatement ;
- demander une copie (archive ZIP : `donnees.json` et ses documents) ;
- demander la suppression.

La copie et la suppression passent par un lien envoyé à son adresse, valable 24 heures : détenir le
lien de suivi ne suffit pas. Une suppression demandée retire aussi les candidatures en cours et
annule les entretiens.

La copie contient aussi les notes de l'équipe sur sa candidature, sans le nom de leurs auteurs.

L'administrateur peut aussi exporter ou supprimer depuis la fiche (demande reçue par écrit) ; un
recruteur peut exporter. Chaque consultation de fiche, export, demande et suppression est inscrite
au journal d'audit. Celui-ci ne garde pas l'adresse réseau d'un visiteur non connecté, sauf pour
les tentatives de connexion.

## Pour les développeurs

Chaque module qui détient des données personnelles implémente `shared/privacy/PersonalData`
(export, fichiers, dernière activité, effacement). Ajouter des données sans le faire, c'est les
oublier dans la purge et dans l'export.

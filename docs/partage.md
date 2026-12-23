# Cabinets de recrutement : clients et partage de candidats

Un cabinet recrute pour plusieurs entreprises. Il tient la liste de ses clients, rattache ses offres à
l'un d'eux et, quand un client utilise aussi TalentHub, peut lui proposer une personne.

## Clients et offres

Un client est d'abord une simple fiche (son nom) dans l'espace du cabinet. Chaque offre peut lui être
rattachée, et la liste des offres se filtre par client. Une fiche ne se supprime plus dès qu'une offre
ou une invitation, même refusée, y est rattachée.

## Relier un client

Le cabinet invite le client avec l'adresse de son site carrière (ou son identifiant). Seul
l'administrateur du client peut accepter ou refuser. Chaque côté peut rompre le lien : plus aucune
demande en attente ne peut alors être acceptée, mais les profils déjà transmis restent chez le client.

## Transmettre une personne : avec son accord

1. Depuis la fiche, le cabinet choisit le client, le CV et écrit un mot.
2. La personne reçoit un e-mail. Le lien montre exactement ce qui serait transmis (nom, e-mail,
   téléphone, ville, CV, mot du cabinet) et combien de temps le client le gardera.
3. Elle accepte ou refuse, dans les 30 jours. Sans accord, rien ne quitte le cabinet.
4. Après accord, le client trouve le profil dans « Profils reçus ». Il l'ajoute à une offre (origine
   « Cabinet », avec son nom) ou l'écarte. Un profil non traité est effacé à l'échéance de sa durée de
   conservation.

Les notes, scores et avis du cabinet ne sont jamais transmis.

## Reprendre l'accord

La personne (avec le même lien) ou le cabinet (« Reprendre le profil ») peuvent annuler la
transmission. Le client efface alors sa copie :

- si la personne n'a pas d'autre candidature chez lui, toute sa fiche est effacée, comme pour une
  demande de suppression ;
- sinon, seule la candidature venue du cabinet est retirée ;
- une personne embauchée n'est pas retirée.

Une demande de suppression faite au cabinet se propage de la même façon à ses clients. La purge à
échéance du cabinet, elle, ne touche pas les clients : chaque entreprise applique sa propre durée.

## Isolation

Les deux entreprises ne lisent jamais les données l'une de l'autre : la transmission est une copie
faite par le serveur, dans l'espace du client, et la sécurité de la base (RLS) s'applique aux deux.
`SharingIT` rejoue le parcours et `TenantIsolationIT` tente d'accéder aux demandes d'une autre
entreprise.

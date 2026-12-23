# Abonnements et console d'administration

## Forfaits

| Forfait | Offres publiées | Comptes actifs | Candidatures par mois | Prix mensuel (HT) |
| --- | --- | --- | --- | --- |
| Essentiel | 5 | 3 | 200 | 490 MAD |
| Croissance | 20 | 10 | 1 000 | 1 490 MAD |
| Entreprise | sans limite | sans limite | 10 000 | 4 900 MAD |

L'administrateur du service modifie les noms, les limites et les prix dans « Forfaits ». Un nouveau
prix s'applique aux factures suivantes.

Un nouvel espace démarre par 14 jours d'essai sur le forfait Croissance, avec un rappel par e-mail
dans les trois derniers jours. Une fois l'essai terminé, publier une offre ou ajouter un compte
demande de choisir un forfait.

## Ce que bloquent les limites

- **Offres et comptes** : la publication ou la création est refusée une fois la limite atteinte.
- **Candidatures** : un candidat n'est jamais refusé à cause du volume. Au-delà, l'entreprise ne
  publie plus de nouvelle offre jusqu'au mois suivant.
- **Alertes** : les administrateurs reçoivent un e-mail à 80 % puis à 100 % d'une limite (une fois
  par ressource et par mois) et voient un bandeau sur l'accueil.
- **Suspension** (décidée par l'éditeur) : plus de publication ni de nouveau compte, et le site
  carrière indique que les candidatures sont momentanément fermées. Les données restent consultables.

Un changement de forfait prend effet tout de suite. Passer à un forfait plus petit est refusé tant
que les offres ou les comptes actifs dépassent ses limites.

## Factures

Le worker émet chaque mois les factures dues, numérotées sans trou par année (`TH-2026-000001`),
avec la TVA à 20 % et une échéance à 15 jours. La facture s'imprime depuis « Abonnement ».

Il n'y a pas de paiement en ligne : l'éditeur enregistre le règlement (date et référence du
virement) ou annule la facture avec un motif.

## Console de l'éditeur

Le compte « administrateur du service » est créé au démarrage à partir de `PLATFORM_ADMIN_EMAIL` et
`PLATFORM_ADMIN_PASSWORD`. Sa console liste les entreprises (forfait, utilisation, montants à
encaisser, conservation des données), les forfaits et son propre journal. Aucune donnée de candidat
n'y apparaît.

## Accès de support

Pour aider un client, l'administrateur du service ouvre un accès à son espace :

- avec un motif obligatoire, pour 30 minutes, sans renouvellement automatique ;
- en lecture seule, sans les CV et documents ni l'export des données des candidats ;
- les administrateurs de l'entreprise sont prévenus par e-mail, et chaque page consultée est inscrite
  à leur journal d'audit ; l'ouverture est aussi inscrite à celui de l'éditeur.

Ces règles sont appliquées par le serveur (`SupportAccessFilter`), pas seulement par l'interface.

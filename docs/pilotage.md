# Tableaux de bord

L'écran « Tableaux de bord » suit le recrutement sur 30 jours, 90 jours ou 12 mois, toutes offres
confondues ou offre par offre, et compare à la période précédente de même durée. La vue « Équité »,
réservée à l'administrateur, est décrite dans [equite.md](equite.md).

## Indicateurs

| Indicateur | Calcul |
| --- | --- |
| Délai moyen d'embauche | De la publication de l'offre à l'entrée dans l'étape « Embauche » ; objectif : 28 jours |
| Candidatures reçues | Candidatures de la période, hors doublons fusionnés |
| Embauchés bien classés | Embauchés dont le score était dans le premier tiers des candidats de leur offre ; objectif : 80 % |
| Première réponse | Du dépôt à la première action de l'équipe (étape, message, refus, entretien), hors saisies manuelles |
| Sans réponse | Candidatures en cours, reçues depuis plus de 7 jours, sans aucune action de l'équipe (à ce jour) |
| Coût par embauche | Dépenses saisies sur la période, divisées par les embauches de la période |

Les volumes (reçues, parcours, entretiens) portent sur les candidatures arrivées pendant la période ;
les embauches, les délais et les dépenses, sur ce qui s'est passé pendant la période. Les semaines et
les mois suivent le fuseau horaire de l'entreprise.

## Temps passé par étape

La base de données enregistre elle-même chaque passage d'une candidature dans une étape
(déclencheur sur `job_application`), quel que soit le chemin : glisser-déposer, règle automatique,
refus, réouverture ou fusion. Une étape retirée d'un pipeline reste dans l'historique. Les
candidatures antérieures à cette version n'ont que leur première étape et leur étape actuelle.

## Dépenses

Les administrateurs et les recruteurs saisissent les dépenses (montant en dirhams, date, et au choix
l'offre et l'origine des candidats). Elles alimentent le coût par embauche, global et par origine.

## Accès et conservation

Un responsable de recrutement ne voit que ses offres, sans les coûts ni la charge de l'équipe. La
purge de conservation ne change pas les statistiques : les candidatures anonymisées restent comptées.

# Contrôle d'équité

Le score sert à classer des candidatures, jamais à juger une personne. Trois protections l'entourent,
et un rapport permet de vérifier le résultat.

## Ce que le score lit

Les compétences, l'expérience (plafonnée à ce que l'offre demande), le niveau d'études, les langues,
la ville, les prétentions et l'intitulé de poste. Il ne lit ni le nom, ni l'âge, ni le genre, ni la
nationalité, ni la situation familiale, ni la photo, ni le questionnaire décrit plus bas.

La lecture des CV suit la même règle :

- un lieu de naissance n'est pas pris pour la ville du candidat ;
- un intitulé, un diplôme ou un niveau écrit au féminin (« Développeuse React », « élève
  ingénieure ») est lu comme au masculin.

`CvInvarianceTest` et `EquityIT` vérifient que deux CV qui ne diffèrent que par la personne obtiennent
le même score.

## Critères refusés dans une offre

Les compétences, les questions de préqualification et leurs choix ne peuvent pas porter sur le sexe,
l'âge, la situation familiale ou la grossesse, la religion, l'origine ou la nationalité, la santé ou le
handicap, les opinions politiques ou syndicales (français, anglais, arabe). L'offre n'est pas
enregistrée, et le message propose la question à poser à la place : « Avez-vous au moins 18 ans ? »,
une autorisation de travail, un besoin d'aménagement pour l'entretien. Un métier reste libre
(« Accompagnement du handicap » est une compétence).

L'article 9 du Code du travail marocain interdit la discrimination fondée sur la race, la couleur, le
sexe, le handicap, la situation conjugale, la religion, l'opinion politique, l'affiliation syndicale,
l'ascendance nationale ou l'origine sociale. L'âge n'y figure pas : l'écarter est un choix du produit.

## Questionnaire facultatif

Désactivé par défaut, un administrateur l'active dans « Entreprise ». Le formulaire de candidature
propose alors le genre et la tranche d'âge, avec « Je préfère ne pas répondre » par défaut. La réponse
n'est demandée qu'au candidat lui-même (jamais à un recruteur qui saisit une candidature), rangée à
part, jamais affichée sur la fiche, comprise dans la copie des données et supprimée avec elles.

## Rapport de répartition

« Tableaux de bord », vue « Équité » (administrateur) : toutes les candidatures notées, ou celles
d'une offre, réparties par genre, tranche d'âge, langue du CV, ville et provenance. Pour chaque
groupe : effectif, score moyen et médian, répartition (moins de 40, 40 à 69, 70 et plus), part de 70
et plus, part arrivée en entretien. Les doublons fusionnés, les candidatures sans score et les profils
anonymisés ne comptent pas.

Un avertissement signale un groupe dont la part est inférieure à 80 % de celle du groupe le mieux
placé. C'est la règle des quatre cinquièmes des directives américaines
([29 CFR 1607.4(D)](https://www.ecfr.gov/current/title-29/section-1607.4)) : un repère pour regarder de
plus près, pas un seuil légal au Maroc.

Un groupe de moins de 5 personnes n'est pas détaillé : un chiffre n'y voudrait rien dire. Pour le genre
et l'âge, qu'on ne lit nulle part ailleurs, il faut aussi qu'on ne puisse reconnaître personne :

- si les personnes masquées sont elles-mêmes moins de 5, le plus petit groupe visible est masqué aussi,
  pour qu'on ne les retrouve pas par soustraction ;
- il n'y a pas de filtre par période : comparer deux dates isolerait les nouveaux candidats.

## Limites

- Un écart n'est pas la preuve d'une discrimination, et l'absence d'écart ne prouve pas l'inverse,
  surtout avec de petits effectifs.
- Les refus de critères reposent sur des formulations connues. Ils ne lisent pas le texte de l'annonce
  et ne voient pas un critère indirect (un quartier, une école).
- Un administrateur qui compare le rapport global à celui de chaque offre, ou le rapport avant et après
  une candidature, peut dans certains cas retrouver la réponse d'une personne. Une publication par lots
  ou avec des effectifs arrondis y remédierait ; ce n'est pas fait.
- Les croisements (genre et âge ensemble) ne sont pas calculés.

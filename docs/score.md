# Le score de pertinence

Chaque candidature reçoit une note de 0 à 100 par rapport à **son** offre. La note sert à trier la
file de travail du recruteur : elle ne refuse jamais personne.

## Principe

Une moyenne pondérée de critères explicites, chacun calculé par une règle lisible et affiché au
recruteur avec la valeur demandée et la valeur trouvée dans le CV :

```
score = 100 × Σ (poids × part remplie) / Σ poids
```

Aucun apprentissage sur les décisions passées : il reproduirait leurs biais. Le genre, la tranche
d'âge et la photo ne sont jamais lus par le modèle.

## Critères (modèle version 3)

| Critère | Poids | Part remplie |
|---|---|---|
| Chaque compétence de l'offre | 1 à 5, choisi dans l'offre | 1 si le CV la nomme ou l'implique (« Spring Boot » implique « Java ») ; 0,5 si elle n'est citée que comme une notion ; 0 sinon |
| Expérience | 4 | durée lue / durée demandée, au plus 1 ; 0,5 si le CV n'en dit rien |
| Diplôme | 3 | 1 au niveau demandé ou plus, 0,5 un cran dessous ou absent, 0 sinon |
| Chaque langue demandée | 2 | 1 au niveau demandé, 0,5 un cran dessous, non précisé, ou si le CV est écrit dans cette langue |
| Lieu (sauf télétravail) | 2 (1 en hybride) | 1 même ville, 0,75 même agglomération, 0 ailleurs |
| Prétentions (si l'offre fixe un salaire) | 2 | 1 dans le budget, 0,5 jusqu'à 10 % au-dessus |
| Métier | 2 | 1 même métier, 0,5 métier proche |

Un critère que la candidature ne permet pas d'évaluer (ville ou prétentions non indiquées) n'entre pas
dans la moyenne. Une expérience ou un diplôme introuvables comptent pour moitié : le silence n'est ni
puni comme un manque, ni récompensé.

## Lecture des CV

PDF, Word et images (reconnaissance optique Tesseract) ; français, anglais et arabe ; mises en page
à deux colonnes. Les compétences et métiers viennent d'un référentiel versionné
(`backend/src/main/resources/referential/` : 169 compétences avec synonymes et implications, 28
métiers) ; une compétence hors référentiel est cherchée telle qu'écrite dans l'offre.

## Critères éliminatoires

Une compétence, une langue ou une question marquée éliminatoire et clairement non remplie place la
candidature « À vérifier ». Un doute (niveau non précisé, langue déduite) ne la signale pas. C'est le
recruteur qui tranche : valider quand même ou confirmer le refus.

## Corrections du recruteur

Le recruteur peut corriger chaque critère (rempli, à moitié, non) et commenter sa correction. Le score affiché
tient compte des corrections ; le score calculé par la machine est conservé à côté pour l'audit, et
chaque correction est tracée.

## Versions

Chaque score garde la version du modèle qui l'a produit (`ScoringModel.VERSION`). Une modification de
l'offre relance le classement de ses candidatures en tâche de fond ; les corrections sont conservées.

## Qualité mesurée

Sur 500 CV fictifs étiquetés indépendamment du score, **tous les profils à retenir figurent dans le
premier tiers** du classement (81 sur 81 ; l'exigence est d'au moins 80 %), avec un nDCG de 0,934.
Détail, erreurs et façon de reproduire : [rapport de pertinence](pertinence/rapport.md).

Ces CV sont générés : le résultat mesure la lecture et les règles, pas la diversité de vrais CV. À
refaire sur un échantillon réel, anonymisé et étiqueté par des recruteurs, avant de s'y fier.

# Rapport de pertinence du classement

Jeu synthétique de 500 CV (graine 2026), classé le 2026-12-23 pour l'offre « Développeur Java Spring Boot » (modèle de score version 2). Les étiquettes viennent du parcours qui a servi à rédiger chaque CV, selon la grille d'un recruteur décrite dans `CvCorpus.judge`, jamais du score.

## Résultats

| Mesure | Résultat | Exigence |
|---|---|---|
| Profils à retenir dans le premier tiers (167 premiers) | 100,0 % (81 sur 81) | au moins 80 % |
| Temps total : réception, lecture et classement | 1 min 17 s | moins de 10 min |
| Dont envoi en rafale des 470 derniers | 0 min 56 s |  |
| Analyse d'un CV seul, médiane / maximum | 0,2 s / 1,8 s | moins de 10 s |
| Précision sur les 81 premiers | 66,7 % |  |
| Précision moyenne (AP) | 0,733 |  |
| nDCG | 0,934 |  |
| Traitements en échec | 0 |  |
| Profils à retenir signalés « À vérifier » | 3 | jamais refusés automatiquement |
| Profils à écarter parmi les 81 premiers, dont signalés « À vérifier » | 27, dont 7 |  |

Un classement au hasard placerait environ 33 % des profils à retenir dans le premier tiers. Les profils à retenir ne sont que 16 % du jeu : la précision sur les premiers rangs est donc une mesure plus exigeante que le seuil demandé. Les profils à écarter qui s'y glissent manquent un critère que le score compte en partie seulement : un peu moins d'expérience que demandé, un français un cran sous le niveau exigé ou des prétentions au-dessus du budget. Le détail du score le montre au recruteur, et seuls les critères éliminatoires de l'offre signalent la candidature.

## Comment reproduire

`mvn verify -Ppertinence` (Docker et Tesseract français, anglais, arabe requis). Le jeu est régénéré à partir de sa graine ; `-Dpertinence.seed` et `-Dpertinence.count` la changent. Les règles de lecture ont été mises au point sur la graine 1, puis mesurées sur la graine 2026.

## Selon le format et la langue du CV

| CV | Nombre | À retenir | Dans le premier tiers | Analyse seule (médiane) |
|---|---|---|---|---|
| PDF | 286 | 46 | 100,0 % | 0,2 s |
| DOCX | 154 | 30 | 100,0 % | 0,2 s |
| PNG | 60 | 5 | 100,0 % | 1,2 s |
| Français | 311 | 49 | 100,0 % |  |
| Anglais | 101 | 11 | 100,0 % |  |
| Arabe | 88 | 21 | 100,0 % |  |
| Deux colonnes | 71 | 10 | 100,0 % |  |

## Selon le parcours

| Parcours | Nombre | À retenir | Score moyen | Dans le premier tiers |
|---|---|---|---|---|
| JAVA_BACKEND | 90 | 50 | 86 | 88 |
| FULLSTACK_JAVA | 40 | 23 | 81 | 39 |
| JAVA_EE | 20 | 7 | 62 | 9 |
| KOTLIN | 15 | 1 | 70 | 8 |
| PHP | 40 | 0 | 52 | 0 |
| DOTNET | 35 | 0 | 53 | 4 |
| PYTHON_DATA | 40 | 0 | 49 | 0 |
| NODE | 30 | 0 | 52 | 3 |
| FRONTEND | 50 | 0 | 42 | 0 |
| MOBILE | 25 | 0 | 51 | 1 |
| DEVOPS | 25 | 0 | 45 | 0 |
| QA | 20 | 0 | 46 | 1 |
| NON_IT | 40 | 0 | 38 | 0 |
| STUDENT | 30 | 0 | 63 | 14 |

## Erreurs

Profils à retenir classés après le premier tiers :

Aucun.

Profils à écarter les mieux classés :

| CV | Rang | Score | Parcours | Format | Langue | Raison de l'écart |
|---|---|---|---|---|---|---|
| cv-433 | 6 | 97 | JAVA_BACKEND | PNG | en | français insuffisant |
| cv-390 | 8 | 97 | JAVA_BACKEND | PNG | fr | français insuffisant |
| cv-372 | 14 | 96 | JAVA_BACKEND | PDF | fr | moins de 2 ans de métier |
| cv-295 | 21 | 94 | KOTLIN | PDF | fr | prétentions hors budget |
| cv-217 | 24 | 94 | JAVA_BACKEND | PDF | fr | moins de 2 ans de métier |
| cv-495 | 29 | 92 | JAVA_BACKEND | PDF | fr | moins de 2 ans de métier |
| cv-191 | 35 | 91 | FULLSTACK_JAVA | PDF | fr | moins de 2 ans de métier |
| cv-155 | 37 | 91 | JAVA_BACKEND | DOCX | fr | français insuffisant |
| cv-066 | 40 | 91 | KOTLIN | PDF | en | moins de 3 ans de métier |
| cv-122 | 43 | 90 | FULLSTACK_JAVA | PDF | fr | français insuffisant |

## Portée de la mesure

Les CV sont fictifs et rédigés par un générateur : la mesure vérifie que la chaîne (extraction, reconnaissance optique, lecture, score) retrouve des parcours connus à travers des formats, des langues et des formulations variés. Elle ne mesure pas l'accord avec de vrais recruteurs sur de vrais CV, qui demanderait des données réelles annotées avec le consentement des candidats.

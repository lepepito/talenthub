# Doublons : détection, fusion, annulation

## Détection

- **Même adresse e-mail** : pas de doublon possible. La nouvelle candidature rejoint la fiche existante, et une
  deuxième candidature à la même offre est signalée dans l'historique au lieu d'être créée.
- **Profils signalés à un recruteur** : même téléphone (quel que soit son format), même fichier de CV, ou même
  nom et même ville (accents et ordre des mots ignorés). La fusion reste une décision humaine, et « Ce n'est
  pas la même personne » écarte la proposition pour de bon.

## Fusion

La fiche ouverte est gardée. L'autre lui apporte ses CV, candidatures, messages, consentements, notes,
évaluations, entretiens, tests, décisions, étiquettes, viviers et relances. Quand les deux ont une
candidature en cours à la même offre, la plus avancée est gardée (une embauche, puis l'étape, puis
l'antériorité) ; l'autre reste dans l'historique. L'adresse de l'autre profil continue de mener à la fiche
gardée.

## Annulation

« Annuler la fusion », sur la fiche, remet chaque personne dans son état d'avant.

Pendant une fusion, la base note elle-même chaque ligne que la fusion modifie ou supprime (déclencheurs de
la migration `V21`, table `row_change`), quel que soit le module qui écrit. L'annulation rejoue ce journal à
l'envers :

- une valeur n'est remise que si elle vaut encore ce que la fusion y avait mis : **ce qui a été modifié
  depuis la fusion est conservé**, et le recruteur voit combien d'éléments sont restés tels quels ;
- ce qui a été **ajouté** depuis (note, entretien, message…) reste sur la fiche où il a été saisi ;
- les sessions de l'espace candidat des deux profils sont fermées, pour qu'une connexion ouverte avec
  l'adresse de l'un ne donne pas accès à la fiche de l'autre ;
- la recherche est réindexée pour les deux personnes.

Plusieurs fusions d'une même fiche s'annulent de la plus récente à la plus ancienne. Une fusion ne s'annule
plus après l'effacement des données de la personne : le journal, qui contient d'anciennes adresses et
d'anciens numéros, est effacé avec elles.

Les fusions faites avant la migration `V21` n'ont pas de journal et ne peuvent pas être annulées.

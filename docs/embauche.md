# Décision collégiale, lettre d'offre et signature

## Décision collégiale

Dans la fiche d'une candidature, onglet « Décision » :

1. Un recruteur demande des avis à une ou plusieurs personnes qui voient la candidature
   (administrateurs, recruteurs, responsable de cette offre), avec un message facultatif. Elles sont
   prévenues par e-mail et la demande apparaît sur leur accueil.
2. Chacune répond favorable, réservé ou défavorable, avec un commentaire. **Elle ne voit pas les avis
   des autres tant qu'elle n'a pas donné le sien**, pour que personne ne s'aligne.
3. Un administrateur, un recruteur ou le responsable de l'offre conclut : proposer le poste ou ne pas
   retenir. Le refus de la candidature reste une action distincte, avec son motif et son e-mail.

Clôturer la candidature annule la demande en cours. Les décisions figurent au journal d'audit.

## Lettre d'offre

La préparation se fait en deux temps : les conditions (langue, salaire, prise de poste, période
d'essai, lieu, date limite de réponse, signataire) remplissent un modèle, puis le texte obtenu se
relit et se retouche avant d'être enregistré en brouillon. Un brouillon se modifie ou se supprime.
Envoyée, la lettre est figée en PDF ; elle peut encore être retirée tant que le candidat n'a pas
répondu. Une seule lettre est en cours à la fois par candidature.

### Modèles

Page « Modèles », onglet « Lettres d'offre ». La plateforme fournit un modèle en français, en anglais
et en arabe, non modifiable : on part de son texte pour écrire le sien.

- Une ligne vide sépare les paragraphes ; `#` et `##` font des titres, `- ` une liste, `**gras**`.
- Variables : `{{candidate.firstName}}`, `{{candidate.lastName}}`, `{{offer.title}}`,
  `{{company.name}}`, `{{contract}}`, `{{startDate}}`, `{{salary}}`, `{{trialPeriod}}`,
  `{{location}}`, `{{respondBy}}`, `{{signatory.name}}`, `{{signatory.role}}`, `{{today}}`.
- `{{#trialPeriod}} … {{/trialPeriod}}` n'apparaît que si la valeur est renseignée.

Une variable inconnue est refusée à l'enregistrement du modèle. Le nom de l'entreprise et sa couleur
forment l'en-tête du PDF.

## Signature en ligne

Le candidat reçoit un lien personnel vers le site carrière (`/signature/…`), sans compte. Il lit la
lettre, la télécharge, puis signe ou décline. Les deux demandent un **code à 6 chiffres** envoyé à son
adresse, valable 15 minutes, à usage unique, avec un nombre d'essais limité ; les demandes sont aussi
limitées en fréquence.

À la signature :

- la copie signée reprend le PDF envoyé, suivi d'une page de certificat : nom saisi, adresse
  vérifiée, date et heure (locale et UTC), adresse IP, navigateur, empreinte SHA-256 du document
  envoyé et référence ;
- la candidature passe à l'étape d'embauche ;
- le candidat reçoit le lien vers sa copie, et l'auteur de la lettre est prévenu.

Sans réponse à la date limite, le lien ne permet plus de signer et une nouvelle lettre peut être
préparée.

### Portée juridique

C'est une **signature électronique simple** : elle prouve qu'une personne ayant accès à la boîte du
candidat a accepté ce document précis. Ce n'est pas une signature qualifiée au sens de la loi
marocaine 53-05 ; pour un acte qui l'exige, il faut un prestataire de services de confiance agréé.

## Données et traçabilité

Les lettres envoyées, les copies signées et les avis (sans le nom de leurs auteurs) sont dans
l'export des données du candidat ; la suppression efface les textes, les commentaires et les
fichiers ([conservation.md](conservation.md)). Les e-mails qui contiennent un lien de signature ou un
code apparaissent masqués dans l'historique de la fiche : l'équipe ne peut pas signer à la place du
candidat.

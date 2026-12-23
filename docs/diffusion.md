# Diffusion des offres et API des partenaires

## Flux des offres

Chaque entreprise a deux flux publics, à donner aux sites d'emploi et agrégateurs :

- `https://<site carrière>/flux.xml` (format `<source><job>…`, lu par la plupart des agrégateurs) ;
- `https://<site carrière>/flux.json`.

Ils ne contiennent que les offres ouvertes, sans les critères éliminatoires ni les pondérations. Le
JSON donne aussi les questions de présélection (identifiant, libellé, type, choix). Ils sont mis en
cache dix minutes. Paramètres facultatifs : `?lang=fr|ar|en` (langue du texte) et `?source=nom`
(minuscules, chiffres, tirets), recopié dans les liens de candidature.

## Reconnaître la source

Le bouton « Diffuser » d'une offre publiée donne un lien par canal (`?source=linkedin`,
`?source=rekrute`, …). La candidature est classée « réseau social », « site d'emploi », « cooptation »
ou « site carrière » ; le détail du paramètre est conservé et figure dans les tableaux de bord.

## API des partenaires

L'administrateur crée une clé par partenaire dans « Entreprise », section « Diffusion ». La clé n'est
affichée qu'une fois, seule son empreinte est conservée, et elle se révoque à tout moment (20 clés
actives au plus). Chaque envoi porte le nom du partenaire et est tracé au journal d'audit.
Limite : 120 requêtes par minute et par clé.

```bash
# Vérifier la clé
curl https://<API>/api/v1/integrations/me -H "Authorization: Bearer $CLE"

# Envoyer une candidature (réponse 202)
curl -X POST https://<API>/api/v1/integrations/offers/<offre>/applications \
  -H "Authorization: Bearer $CLE" \
  -F 'application={"firstName":"Salma","lastName":"Berrada","email":"salma@exemple.ma",
       "phone":"+212 661 00 22 33","consent":true};type=application/json' \
  -F 'cv=@cv.pdf'
```

- `<offre>` est le dernier segment de l'adresse de l'offre (champ `slug` du flux JSON).
- `consent` atteste que le partenaire a recueilli l'accord du candidat ; l'accord pour le vivier ne
  passe pas par lui.
- `answers` (`{"<identifiant de question>": "réponse"}`) est facultatif : sans réponse à une question
  éliminatoire, la candidature arrive « à vérifier ».
- CV : PDF, DOCX, PNG ou JPEG, 10 Mo au plus. Il est analysé et classé comme les autres.
- La réponse est la même si la personne avait déjà postulé.

Erreurs : `401` clé absente ou révoquée, `404` offre introuvable ou clôturée, `400` champ invalide,
`429` trop de requêtes.

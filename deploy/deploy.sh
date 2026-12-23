#!/usr/bin/env bash
# Déploie une version sur ce serveur : ./deploy/deploy.sh <recette|production> <référence git>
# La base est sauvegardée avant ; si la nouvelle version ne démarre pas, l'ancienne est remise.
set -euo pipefail

environnement=${1:-}
reference=${2:-}
case "$environnement" in
  recette | production) ;;
  *) echo "Usage : $0 <recette|production> <référence git>" >&2; exit 2 ;;
esac
[[ $reference =~ ^[A-Za-z0-9._/-]+$ ]] || { echo "Référence git invalide : « $reference »" >&2; exit 2; }

cd "$(dirname "$0")/.."
fichier="deploy/env/$environnement.env"
[[ -f $fichier ]] || { echo "$fichier manquant (partir de $fichier.example)" >&2; exit 2; }

compose() {
  docker compose --env-file "$fichier" -p "talenthub-$environnement" -f compose.yaml -f deploy/compose.server.yaml "$@"
}

demarrer() {
  compose up --detach --build --wait --wait-timeout 600 --remove-orphans
}

precedente=$(git rev-parse HEAD)
git fetch --quiet --tags origin
# Une branche désigne sa dernière version publiée, pas la copie locale.
git checkout --quiet --detach "$(git rev-parse --verify --quiet "origin/$reference" || git rev-parse --verify "$reference^{commit}")"

if [[ -n $(compose ps --status running --quiet postgres) ]]; then
  mkdir -p backups
  sauvegarde="backups/$environnement-$(date +%Y%m%d-%H%M%S).dump"
  compose exec -T postgres pg_dump -U talenthub -Fc talenthub > "$sauvegarde"
  echo "Base sauvegardée : $sauvegarde"
  # On garde les sept dernières.
  ls -1t backups/"$environnement"-*.dump | tail -n +8 | xargs -r rm --
fi

if ! demarrer; then
  compose logs --no-color --tail 100 api worker >&2 || true
  echo "La version $reference ne démarre pas : retour à $precedente" >&2
  git checkout --quiet --detach "$precedente"
  demarrer
  exit 1
fi
echo "Version $(git rev-parse --short HEAD) en service ($environnement)."

#!/usr/bin/env bash
# Déploie (ou met à jour) la recette sur le serveur.
# Prérequis : les deux dépôts clonés côte à côte, sur leur branche main, et un fichier .env.recette
# à la racine de prime-transport-api (modèle : .env.recette.example).
# Usage : scripts/deploy-recette.sh
set -euo pipefail

API_DIR="$(cd "$(dirname "$0")/.." && pwd)"
FRONT_DIR="$(cd "$API_DIR/../tuto_angular_dsfr" 2>/dev/null && pwd)" || {
	echo "Dépôt du front introuvable : il doit être cloné dans $API_DIR/../tuto_angular_dsfr" >&2
	exit 1
}
ENV_FILE="$API_DIR/.env.recette"
COMPOSE=(docker compose -f "$API_DIR/compose.recette.yml" --env-file "$ENV_FILE")

if [[ ! -f "$ENV_FILE" ]]; then
	echo "Fichier $ENV_FILE manquant : copier .env.recette.example et remplacer chaque valeur." >&2
	exit 1
fi
if grep -q '=changeme$' "$ENV_FILE"; then
	echo "$ENV_FILE contient encore des valeurs « changeme »." >&2
	exit 1
fi

# Récupère la dernière version de main, sans jamais fusionner ni écraser de modification locale.
for dir in "$API_DIR" "$FRONT_DIR"; do
	branch="$(git -C "$dir" branch --show-current)"
	if [[ "$branch" != "main" ]]; then
		echo "$dir est sur la branche « $branch » : la recette se déploie depuis main." >&2
		exit 1
	fi
	echo "==> git pull dans $dir"
	git -C "$dir" pull --ff-only
done

echo "==> Construction des images et (re)démarrage des conteneurs"
"${COMPOSE[@]}" up -d --build --remove-orphans

echo "==> Nettoyage des anciennes images"
docker image prune -f >/dev/null

"${COMPOSE[@]}" ps
echo "Recette : https://$(grep '^DOMAINE=' "$ENV_FILE" | cut -d= -f2)"

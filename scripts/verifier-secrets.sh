#!/bin/sh
# Cherche des secrets (mots de passe, jetons, clés) avant qu'ils partent sur GitHub.
# Utilise gitleaks dans Docker : rien à installer à part Docker.
#
#   scripts/verifier-secrets.sh            -> fichiers prêts à être commités (git add)
#   scripts/verifier-secrets.sh --tout     -> tout l'historique Git du dépôt
#   scripts/verifier-secrets.sh --installer -> lance la vérification avant CHAQUE commit
#
# Code de sortie 1 = secret trouvé : le commit doit être corrigé.
set -eu

GITLEAKS_IMAGE="ghcr.io/gitleaks/gitleaks:v8.30.1"
RACINE="$(git rev-parse --show-toplevel)"

case "${1:-}" in
	--installer)
		CROCHET="$RACINE/.git/hooks/pre-commit"
		printf '#!/bin/sh\nexec "%s/scripts/verifier-secrets.sh"\n' "$RACINE" > "$CROCHET"
		chmod +x "$CROCHET"
		echo "Vérification installée : elle tournera avant chaque commit."
		exit 0
		;;
	--tout) MODE="git" ;;
	"") MODE="git --pre-commit --staged" ;;
	*) echo "Option inconnue : $1" >&2; exit 2 ;;
esac

# MSYS_NO_PATHCONV : évite que Git Bash (Windows) transforme /depot en chemin Windows.
# GIT_CONFIG_* : autorise Git (dans le conteneur) à lire un dépôt appartenant à un autre
# utilisateur, sinon il refuse (« dubious ownership »), notamment dans la CI sous Linux.
# shellcheck disable=SC2086
MSYS_NO_PATHCONV=1 docker run --rm -v "$RACINE:/depot" -w /depot \
	-e GIT_CONFIG_COUNT=1 -e GIT_CONFIG_KEY_0=safe.directory -e GIT_CONFIG_VALUE_0=/depot \
	"$GITLEAKS_IMAGE" \
	$MODE --config /depot/.gitleaks.toml --redact --no-banner --verbose /depot

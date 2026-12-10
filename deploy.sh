#!/usr/bin/env bash
# Vérifie le fichier .env puis (re)construit et démarre l'application.
# DRY_RUN=1 ./deploy.sh  -> vérifie seulement le .env, ne démarre rien.
set -euo pipefail
cd "$(dirname "$0")"

[ -f .env ] || { echo "✗ Fichier .env absent. Faites : cp .env.example .env  puis éditez-le."; exit 1; }

# Lecture simple de .env (sans exécuter son contenu) : dernière occurrence, guillemets retirés.
get() { grep -E "^$1=" .env | tail -1 | cut -d= -f2- | sed -E 's/^"(.*)"$/\1/; s/^'"'"'(.*)'"'"'$/\1/'; }

DOMAIN=$(get DOMAIN); POSTGRES_PASSWORD=$(get POSTGRES_PASSWORD)
JWT_SECRET=$(get JWT_SECRET); ADMIN_PASSWORD=$(get ADMIN_PASSWORD)
err=0
fail() { echo "✗ $1"; err=1; }

[ -n "$DOMAIN" ] || fail "DOMAIN est vide."
for v in POSTGRES_PASSWORD JWT_SECRET ADMIN_PASSWORD; do
  case "${!v}" in *changez-moi*|"") fail "$v contient encore la valeur d'exemple ou est vide." ;; esac
done
[ "${#POSTGRES_PASSWORD}" -ge 12 ] || fail "POSTGRES_PASSWORD : 12 caractères minimum."
[ "${#ADMIN_PASSWORD}" -ge 12 ]    || fail "ADMIN_PASSWORD : 12 caractères minimum."
[ "${#JWT_SECRET}" -ge 32 ]        || fail "JWT_SECRET : 32 caractères minimum."
[ "$(get CURRENCY)" = "MGA" ] && [ "$(get MONEY_SCALE)" != "0" ] && fail "CURRENCY=MGA exige MONEY_SCALE=0."

[ "$err" -eq 0 ] || { echo "Corrigez le fichier .env puis relancez."; exit 1; }
echo "✓ Fichier .env valide."
[ "${DRY_RUN:-0}" = "1" ] && exit 0

docker compose up -d --build
echo "✓ Démarré. Le backend met environ 30 à 60 secondes à être prêt. Suivi : docker compose logs -f backend"

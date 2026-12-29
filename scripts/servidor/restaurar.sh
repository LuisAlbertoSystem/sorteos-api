#!/usr/bin/env bash
# Restaura una copia de la base (archivo .dump de ./respaldos). Reemplaza TODO lo actual.
#   sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/restaurar.sh respaldos/base-2026-12-24-1700.dump
set -euo pipefail
DIR="${DIR:-/opt/lecherazos}"
cd "$DIR/sorteos-api"
C="docker compose -f docker-compose.prod.yml"
archivo="${1:?Indica el archivo .dump a restaurar}"
[ -f "$archivo" ] || { echo "No existe $archivo"; exit 1; }

$C stop api
$C exec -T db pg_restore -U postgres -d sorteos_db --clean --if-exists --no-owner < "$archivo"
$C start api
echo "Base restaurada desde $archivo"

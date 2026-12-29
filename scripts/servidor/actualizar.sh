#!/usr/bin/env bash
# Trae la última versión de las ramas configuradas y la pone en marcha.
# Antes guarda una copia de la base y anota las versiones actuales para poder volver atrás.
#   sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/actualizar.sh
set -euo pipefail
DIR="${DIR:-/opt/lecherazos}"
cd "$DIR/sorteos-api"
C="docker compose -f docker-compose.prod.yml"

f=$(date +%F-%H%M)
echo "1/3 Copia de la base antes de actualizar"
mkdir -p respaldos
$C exec -T db pg_dump -U postgres -d sorteos_db -Fc > "respaldos/antes-de-actualizar-$f.dump"
echo "$f api=$(git rev-parse HEAD) web=$(git -C ../sorteos-web rev-parse HEAD) respaldo=respaldos/antes-de-actualizar-$f.dump" >> "$DIR/versiones.log"

echo "2/3 Código nuevo"
git pull --ff-only
git -C ../sorteos-web pull --ff-only

echo "3/3 Reconstruir y reiniciar (la sala se corta unos segundos)"
$C up -d --build
echo "Hecho. Si algo falla: sudo bash $DIR/sorteos-api/scripts/servidor/volver-atras.sh"

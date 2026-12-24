#!/usr/bin/env bash
# Vuelve a la versión anterior a la última actualización (la anotada en versiones.log).
#   sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/volver-atras.sh
# Si esa actualización cambió la base de datos (migración nueva de Flyway), la versión vieja no
# arranca con la base nueva: el script lo detecta y ofrece restaurar la copia previa.
set -euo pipefail
DIR="${DIR:-/opt/lecherazos}"
cd "$DIR/sorteos-api"
C="docker compose -f docker-compose.prod.yml"

linea=$(tail -n 1 "$DIR/versiones.log" 2>/dev/null) || true
[ -n "$linea" ] || { echo "No hay versiones anotadas: nunca se usó actualizar.sh."; exit 1; }
api=$(echo "$linea" | sed -n 's/.*api=\([0-9a-f]*\).*/\1/p')
web=$(echo "$linea" | sed -n 's/.*web=\([0-9a-f]*\).*/\1/p')
respaldo=$(echo "$linea" | sed -n 's/.*respaldo=\([^ ]*\).*/\1/p')

echo "Volviendo a api=$api web=$web"
git checkout --quiet "$api"
git -C ../sorteos-web checkout --quiet "$web"
$C up -d --build

sleep 60
if ! $C ps api | grep -q healthy; then
  echo "La API vieja no arranca (probablemente la base ya fue migrada)."
  read -rp "¿Restaurar la copia $respaldo? Se pierde lo ocurrido desde la actualización [s/N] " r
  if [ "$r" = "s" ]; then
    bash "$DIR/sorteos-api/scripts/servidor/restaurar.sh" "$respaldo"
  fi
fi
echo "Para volver a seguir la rama más adelante: git checkout <rama> en ambas carpetas y actualizar.sh"

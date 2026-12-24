#!/usr/bin/env bash
# Convierte en administrador una cuenta ya registrada en la web.
#   sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/hacer-admin.sh tu_correo@dominio.com
set -euo pipefail
DIR="${DIR:-/opt/lecherazos}"
cd "$DIR/sorteos-api"
correo=$(echo "${1:?Indica el correo de la cuenta}" | tr '[:upper:]' '[:lower:]')
case "$correo" in *\'*) echo "Correo no válido"; exit 1;; esac
n=$(docker compose -f docker-compose.prod.yml exec -T db psql -U postgres -d sorteos_db -tAc \
  "UPDATE usuarios SET rol = 'ADMIN' WHERE correo = '$correo' RETURNING id" | grep -c . || true)
if [ "$n" -eq 1 ]; then
  echo "$correo ahora es administrador. Cierra sesión en la web y vuelve a entrar."
else
  echo "No hay ninguna cuenta con $correo. Regístrate primero en la web."
  exit 1
fi

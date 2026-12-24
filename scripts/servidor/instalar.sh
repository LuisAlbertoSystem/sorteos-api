#!/usr/bin/env bash
# Instala Lecherazos en un servidor Ubuntu limpio (VPS). Ejecutar con sudo:
#   curl -fsSL https://raw.githubusercontent.com/LuisAlbertoSystem/sorteos-api/main/scripts/servidor/instalar.sh -o instalar.sh
#   sudo DOMINIO=tudominio.com bash instalar.sh
#
# Variables opcionales (con sus valores por omisión):
#   DIR=/opt/lecherazos
#   REPO_API=https://github.com/LuisAlbertoSystem/sorteos-api.git   RAMA_API=main
#   REPO_WEB=https://github.com/LuisAlbertoSystem/sorteos-web.git   RAMA_WEB=main
#   TUNNEL_TOKEN=...   (si no está, lo pide sin mostrarlo en pantalla)
set -euo pipefail

DIR="${DIR:-/opt/lecherazos}"
REPO_API="${REPO_API:-https://github.com/LuisAlbertoSystem/sorteos-api.git}"
REPO_WEB="${REPO_WEB:-https://github.com/LuisAlbertoSystem/sorteos-web.git}"
RAMA_API="${RAMA_API:-main}"
RAMA_WEB="${RAMA_WEB:-main}"

[ "$(id -u)" -eq 0 ] || { echo "Ejecútalo con sudo."; exit 1; }
[ -n "${DOMINIO:-}" ] || { echo "Falta el dominio: sudo DOMINIO=tudominio.com bash instalar.sh"; exit 1; }

echo "1/5 Docker"
if ! command -v docker >/dev/null 2>&1; then
  curl -fsSL https://get.docker.com | sh
fi
command -v git >/dev/null 2>&1 || { apt-get update -y && apt-get install -y git; }
systemctl enable --now docker >/dev/null

echo "2/5 Código"
mkdir -p "$DIR"
traer() { # carpeta repo rama
  if [ -d "$DIR/$1/.git" ]; then
    git -C "$DIR/$1" fetch --quiet origin "$3" && git -C "$DIR/$1" checkout --quiet "$3" && git -C "$DIR/$1" pull --quiet --ff-only
  else
    git clone --quiet --branch "$3" "$2" "$DIR/$1"
  fi
}
traer sorteos-api "$REPO_API" "$RAMA_API"
traer sorteos-web "$REPO_WEB" "$RAMA_WEB"
cd "$DIR/sorteos-api"

echo "3/5 Claves (.env)"
if [ ! -f .env ]; then
  if [ -z "${TUNNEL_TOKEN:-}" ]; then
    read -rsp "Pega el token del túnel de Cloudflare y pulsa Enter: " TUNNEL_TOKEN; echo
  fi
  [ -n "$TUNNEL_TOKEN" ] || { echo "Sin token no hay túnel. Vuelve a ejecutar cuando lo tengas."; exit 1; }
  umask 077
  cat > .env <<EOF
PUBLIC_WEB_URL=https://$DOMINIO
TUNNEL_TOKEN=$TUNNEL_TOKEN
DB_PASSWORD=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 48)
DB_POOL=30
DIAS_RESPALDO=14
MAIL_USERNAME=
MAIL_PASSWORD=
EOF
  echo "   .env creado (solo lo puede leer root)."
else
  echo "   .env ya existe: se conserva."
fi
mkdir -p respaldos

echo "4/5 Levantar (la primera vez tarda unos minutos: compila la API y la web)"
docker compose -f docker-compose.prod.yml up -d --build

echo "5/5 Esperar a que la API responda"
for _ in $(seq 1 60); do
  if curl -fsS "http://127.0.0.1:${WEB_PUERTO_LOCAL:-8081}/api/sorteos?page=0&size=1" >/dev/null 2>&1; then
    echo
    echo "Listo. Abre https://$DOMINIO"
    echo "Luego: regístrate en la web y conviértete en administrador con"
    echo "   sudo bash $DIR/sorteos-api/scripts/servidor/hacer-admin.sh tu_correo@dominio.com"
    exit 0
  fi
  sleep 5; printf "."
done
echo
echo "La API no respondió en 5 minutos. Revisa: docker compose -f docker-compose.prod.yml logs --tail 80 api"
exit 1

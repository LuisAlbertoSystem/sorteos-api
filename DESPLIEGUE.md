# Despliegue con Docker Compose

> **¿Vas a publicarlo con tu dominio?** Sigue [docs/PRODUCCION.md](docs/PRODUCCION.md): servidor, túnel de Cloudflare, copias diarias y scripts de instalación. Esta guía describe la pila local.

`sorteos-api/` y `../sorteos-web` deben estar una junto a la otra.

## La puerta única

Solo se publica un puerto: **8081**, el nginx de la web. Ese nginx sirve la página y reenvía `/api/` y `/uploads/` a la API
(`api:8080`, dentro de la red de Docker). Consecuencias:

- La API y PostgreSQL **no** tienen puertos públicos.
- La web y la API comparten origen: no hace falta CORS en producción (`CORS_ORIGINS` solo sirve en desarrollo) y la web se compila con `VITE_API_ORIGIN` vacío.
- La API calcula la IP real de cada visitante (límites de intentos) con la cabecera `X-Forwarded-For` que añade ese nginx.
  Solo confía en ella si la conexión viene de una red privada. En el nginx de la web debe estar
  `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;` (y `X-Forwarded-Proto`/`Host`). Si pones otro proxy delante (Caddy, Cloudflare…), configura en el nginx de la web `real_ip_header`/`set_real_ip_from` para que `$remote_addr` sea la IP del visitante.

## 1. Preparar variables

```powershell
copy .env.example .env
```

Edita `.env`: `DB_PASSWORD`, `JWT_SECRET` (aleatorio, **mínimo 32 caracteres**, mejor 64: la API no arranca si es más corto), credenciales de Gmail (opcional: sin `MAIL_USERNAME` no se envían correos) y deja `VITE_API_ORIGIN` vacío.

## 2. Levantar

```powershell
docker compose up -d --build
docker compose ps        # db y api deben aparecer como "healthy"
```

- Web: `http://localhost:8081`
- Salud de la API (desde dentro): `docker compose exec api curl -s localhost:8080/actuator/health`
- Desde fuera, a través de la puerta única, solo si nginx lo permite; por defecto `/actuator` no se reenvía.

El orden de arranque lo controlan los healthchecks: `db` (pg_isready) → `api` (`/actuator/health`) → `web`.
Flyway crea o actualiza las tablas al arrancar la API.

## 3. Volúmenes (qué guardar)

| Volumen | Contiene | Nota |
|---|---|---|
| `pgdata` | Base de datos | Respáldalo con `pg_dump` (abajo) |
| `uploads` | Imágenes de sorteos y QR de pago | Públicas (`/uploads/...`) |
| `comprobantes` | Fotos de vouchers de pago de los clientes | **Privadas**: solo el administrador las ve vía API. Son datos personales: respáldalas y protégelas |

Ninguno se borra al reiniciar ni al reconstruir las imágenes. `docker compose down -v` **sí** los borra: no lo uses en producción.

## 4. Crear el administrador

Regístrate desde la web y luego:

```powershell
docker compose exec db psql -U postgres -d sorteos_db -c "UPDATE usuarios SET rol = 'ADMIN' WHERE correo = 'tu_correo@dominio.com';"
```

(el correo en minúsculas; cierra sesión y vuelve a entrar).

## 5. Copias de seguridad

Base de datos (diaria, desde el servidor, con cron o el programador de tareas):

```bash
docker compose exec -T db pg_dump -U postgres -d sorteos_db -Fc > respaldo_$(date +%F).dump
# restaurar en una base vacía:
docker compose exec -T db pg_restore -U postgres -d sorteos_db --clean --if-exists < respaldo_2026-01-01.dump
```

Archivos (uploads y comprobantes):

```bash
docker run --rm -v sorteos-api_uploads:/datos -v "$PWD":/copia alpine tar czf /copia/uploads_$(date +%F).tgz -C /datos .
docker run --rm -v sorteos-api_comprobantes:/datos -v "$PWD":/copia alpine tar czf /copia/comprobantes_$(date +%F).tgz -C /datos .
```

(el prefijo `sorteos-api_` es el nombre de la carpeta del proyecto; compruébalo con `docker volume ls`). Guarda los respaldos **fuera** del servidor y prueba restaurarlos de vez en cuando.

## 6. Antes de publicar en internet

- Pon **HTTPS** delante de la puerta 8081 (Caddy, nginx del proveedor, Cloudflare…) con tu dominio. Todo el tráfico, incluidas las sesiones, debe ir cifrado.
- Con la puerta única no cambies nada más en la web: sigue con `VITE_API_ORIGIN` vacío.
- No publiques los puertos 5432 ni 8080. Revisa que el firewall solo deje pasar 80/443.
- Define `JWT_SECRET` y `DB_PASSWORD` largos y únicos. Cambiar `JWT_SECRET` cierra todas las sesiones.
- La zona horaria es `America/Lima` (`TZ` en el compose y el Dockerfile); no la cambies o las horas de reserva saldrán desfasadas.
- El sorteo verificable necesita que la API salga a internet (consulta `api.drand.sh`, `api2.drand.sh` y `drand.cloudflare.com`). Si no pudiera, el administrador puede reintentar el botón «Sortear» luego, o usar el modo manual.
- Revisa con un abogado los requisitos y las bases legales de los sorteos en tu país.

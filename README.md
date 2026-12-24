# Lecherazos: API de sorteos (sorteos-api)

Backend de la plataforma de sorteos **Lecherazos**: Spring Boot 4.1, Java 25, PostgreSQL, JWT y Flyway.
El frontend vive en `../sorteos-web`. El contrato entre los dos está en [`docs/CONTRATO-V2.md`](docs/CONTRATO-V2.md)
(rutas, campos y códigos de estado). Si algo cambia, se cambia primero ahí.

Qué hace:

- Sorteos de números (0 a N-1): la gente reserva, paga por Yape/Plin, reporta su código de operación y el administrador confirma.
- **Sorteo verificable**: el ganador sale de una señal pública de aleatoriedad (faro drand) y cualquiera puede recalcularlo en su navegador.
- Reservas que vencen solas, devoluciones al cancelar, auditoría de las acciones del administrador, estadísticas y reporte CSV.

## Requisitos

- Java 25 y Maven (o el `mvnw` incluido), o solo Docker.
- PostgreSQL 16.

## Correr en local

1. Crea la base y el usuario de PostgreSQL (por defecto `sorteos_db`, usuario `postgres`, puerto 5432).
2. Define las variables (en tu terminal o en un archivo `secrets.properties` junto al `pom.xml`, que no se sube a git):

   ```powershell
   $env:DB_PASSWORD = "tu_clave_de_postgres"
   $env:JWT_SECRET  = "una-clave-aleatoria-de-al-menos-32-caracteres-mejor-64"
   ```

3. Arranca:

   ```powershell
   .\mvnw spring-boot:run
   ```

   Flyway crea o actualiza las tablas solo. Comprueba: `http://localhost:8080/api/test` responde `{"mensaje":"Servidor funcionando"}`
   y `http://localhost:8080/actuator/health` responde `{"status":"UP"}`.

4. El frontend (`../sorteos-web`) se levanta con `npm run dev` (puerto 5173, ya permitido por CORS).

## Correr con Docker

Todo junto (PostgreSQL + API + web, una sola puerta en `http://localhost:8081`):

```powershell
copy .env.example .env      # y edita los valores
docker compose up -d --build
```

Más detalle, copias de seguridad y publicación en internet: [`DESPLIEGUE.md`](DESPLIEGUE.md).

## Variables de entorno

| Variable | Para qué | Por defecto |
|---|---|---|
| `DB_URL` | URL JDBC de PostgreSQL | `jdbc:postgresql://localhost:5432/sorteos_db` |
| `DB_USERNAME` / `DB_PASSWORD` | Usuario y clave de la base | `postgres` / (obligatoria) |
| `JWT_SECRET` | Secreto de las sesiones. **Mínimo 32 bytes**; si es más corto la API no arranca | (obligatoria) |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | Cuenta de Gmail (contraseña de aplicación) para los avisos. Vacío = no se envían correos, solo se anotan en el log | vacío |
| `CORS_ORIGINS` | Orígenes del frontend permitidos, separados por coma. Solo hace falta en desarrollo | `http://localhost:5173` |
| `APP_UPLOAD_DIR` | Carpeta de imágenes públicas (sorteos y QR, se sirven en `/uploads`) | `uploads` (en Docker `/data/uploads`) |
| `APP_COMPROBANTES_DIR` | Carpeta **privada** de vouchers de pago (nunca se sirve como archivo) | `comprobantes` (en Docker `/data/comprobantes`) |
| `APP_ZONA_HORARIA` | Zona de las fechas | `America/Lima` |

Otros ajustes están en `src/main/resources/application.properties` (minutos de reserva, máximo de números sin pagar,
endpoints del faro, tarea automática de sorteo).

### Zona horaria

Las fechas del contrato viajan sin zona y se interpretan como **hora de Lima**. Para que dé igual dónde corra la API
(por ejemplo, Docker usa UTC por defecto), `main` fija `TimeZone.setDefault("America/Lima")` antes de arrancar, y además
están `TZ=America/Lima` y `-Duser.timezone=America/Lima` en el Dockerfile, `TZ` en `docker-compose.yml`, y
`spring.jackson.time-zone` / `hibernate.jdbc.time_zone` en `application.properties`.

## Base de datos

Las tablas las gestiona **Flyway** (`src/main/resources/db/migration`); Hibernate solo valida (`ddl-auto=validate`).
`V1__esquema.sql` es idempotente: funciona con una base vacía y también con una base que creó antes Hibernate con
`ddl-auto=update` (se adopta como versión 0 y se le agrega lo que falta). Para cambios futuros crea `V2__...sql`, nunca edites una migración ya aplicada.

## Crear el primer administrador

Regístrate desde la web (o con `POST /api/usuarios`) y promueve la cuenta en PostgreSQL:

```sql
UPDATE usuarios SET rol = 'ADMIN' WHERE correo = 'tu_correo@dominio.com';
```

Con Docker: `docker compose exec db psql -U postgres -d sorteos_db` y pega la línea. El correo va en minúsculas.
Cierra sesión y vuelve a entrar para que el token lleve el rol nuevo.

## Flujo de un sorteo verificable

1. **Crear** (`POST /api/sorteos`): título, premio, bases, total de números, precio, máximo por persona.
2. **Vender**: la gente reserva (`/api/boletos/comprar/{id}`), paga, reporta el código (`/api/boletos/reportar-pago`, un código puede cubrir varios números) y el administrador confirma (`/api/admin/pagos/confirmar`).
3. **Cerrar** (`POST /api/sorteos/{id}/cerrar`): se libera lo no pagado, se **congela la lista** de números vendidos, se publica su hash
   (`sha256` de `lecherazos-v1|participantes|<id>` + los números, uno por línea) y se fija una **ronda futura del faro drand** (la primera que se emita pasado 1 minuto).
   Nadie, ni el administrador, puede cambiar la lista ni conocer el resultado a partir de ese momento.
4. **Sortear**: cuando el faro emite esa ronda, una tarea de la API (cada 5 s) o el botón del administrador (`POST /api/sorteos/{id}/sortear`) obtiene la señal
   de al menos dos servidores independientes (si se contradicen, no sortea), y deriva el ganador con
   `HMAC-SHA256(clave = aleatoriedad del faro, mensaje = "lecherazos-v1|id|hash|ronda|intento")`, descartando valores que sesgarían el resultado.
5. **Verificar** (`GET /api/sorteos/{id}/verificacion`, público): trae la lista, el hash, la ronda, la firma del faro y el resultado. El navegador recalcula todo
   (incluida la firma BLS del faro), así que no hay que confiar en el servidor. El algoritmo exacto está en el contrato y en `verificable/AlgoritmoLecherazos.java`.

El modo manual (`POST /api/sorteos/{id}/finalizar` con el número ganador) sigue disponible y queda marcado como `MANUAL`.

## Lluvia de nombres (varios ganadores, en vivo)

Un sorteo con `modalidad: "LLUVIA"` tiene varios premios y suplentes (`cantidadGanadores` 1–20, `suplentes` 0–10; por defecto 3 y 2).
Al cerrar usa el algoritmo `lecherazos-v2`: con la misma señal del faro saca las posiciones una por una, sin repetir, y las guarda en
`resultados_sorteo`, que la base no deja modificar. La sala pública `GET /api/sorteos/{id}/sala` da lo necesario para que todos vean la misma
función: los nombres abreviados de quienes participan («Ana M.», solo con la lista ya congelada), el resultado y el instante en que empieza
(resultado + 3 s). La animación no decide nada: solo reproduce un resultado que ya existe y que cualquiera puede recalcular.
Los detalles están en el contrato (`docs/CONTRATO-V2.md`).

## Pruebas

No hace falta Java instalado: se corren con Docker contra un PostgreSQL desechable.

```bash
docker network create sorteos-test
docker run -d --rm --name sorteos-pg-test --network sorteos-test -e POSTGRES_PASSWORD=test -e POSTGRES_DB=sorteos_test postgres:16
MSYS_NO_PATHCONV=1 docker run --rm --network sorteos-test -v "$PWD:/app" -v sorteos-m2:/root/.m2 -w /app \
  -e DB_URL=jdbc:postgresql://sorteos-pg-test:5432/sorteos_test -e DB_PASSWORD=test -e JWT_SECRET=$(printf 'k%.0s' {1..64}) \
  maven:3.9-eclipse-temurin-25 mvn -B test
docker stop sorteos-pg-test
```

Con Java local basta `./mvnw test` con las mismas variables `DB_URL`, `DB_PASSWORD` y `JWT_SECRET`.
Las pruebas incluyen integración (seguridad, compras concurrentes, pagos, sorteo verificable con un faro simulado, Flyway) y un vector fijo del algoritmo `lecherazos-v1`.

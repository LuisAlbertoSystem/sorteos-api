# Poner Lecherazos en producción (dominio propio, siempre encendido)

Con un dominio y un servidor en la nube (VPS), la plataforma deja de depender de una laptop:

- **Enlace fijo**, por ejemplo `https://tudominio.com/j/4PCP`. El QR impreso o fijado en el LIVE no cambia nunca.
- **Encendida las 24 horas**, aunque apagues tu PC.
- **HTTPS automático** y sin abrir puertos: entra por un túnel con nombre de Cloudflare.
- **Copias diarias** de la base y de las imágenes, con scripts para volver atrás.

## Qué necesitas

| | Para qué | Notas |
|---|---|---|
| Un **dominio** | La dirección fija | Cualquier registrador |
| Una cuenta de **Cloudflare** (plan gratis) | DNS, HTTPS y el túnel | El dominio se «agrega» a Cloudflare |
| Un **VPS con Ubuntu 24.04** | Donde vive la plataforma | 2 CPU / 4 GB para cientos de personas a la vez; 4 CPU / 8 GB para LIVE de ~1000 |

## Paso 1. Dominio en Cloudflare (unos 10 minutos + espera del DNS)

1. Compra el dominio.
2. En Cloudflare: **Add a domain** → escribe el dominio → plan **Free**.
3. Cloudflare te da **dos nameservers**. Ponlos en el registrador donde compraste el dominio, en lugar de los que trae. El cambio tarda desde minutos hasta unas horas.

## Paso 2. Crear el túnel (5 minutos)

1. En Cloudflare: **Zero Trust → Networks → Tunnels → Create a tunnel → Cloudflared**. Ponle de nombre `lecherazos`.
2. En «Install connector», elige **Docker** y copia el texto largo que va después de `--token`. Ese es el **token del túnel**: guárdalo como una contraseña y no lo pegues en chats.
3. En **Public Hostname**:
   - Domain: `tudominio.com`, sin subdominio.
   - Service: `HTTP` → `web:80` si usarás el VPS, o `localhost:8081` si usarás tu PC (opción de abajo).

### Opción para hoy mismo: dominio fijo desde tu PC

Mientras no tengas el VPS, el túnel con nombre también funciona desde la PC. El enlace ya es tu dominio y no cambia, aunque la PC siga teniendo que estar encendida.

- Usa `localhost:8081` como Service.
- Instálalo como servicio de Windows desde PowerShell como administrador:

  ```powershell
  & "C:\Program Files (x86)\cloudflared\cloudflared.exe" service install EL_TOKEN
  ```

- En el panel en vivo, pon `https://tudominio.com` como URL pública.

## Paso 3. Instalar en el VPS (unos 15 minutos)

Entra al VPS por SSH y ejecuta:

```bash
curl -fsSL https://raw.githubusercontent.com/LuisAlbertoSystem/sorteos-api/main/scripts/servidor/instalar.sh -o instalar.sh
sudo DOMINIO=tudominio.com bash instalar.sh
```

El script hace esto:

1. instala Docker;
2. descarga la API y la web en `/opt/lecherazos`;
3. pide el token del túnel sin mostrarlo en pantalla;
4. crea `.env` con claves aleatorias, que solo puede leer root;
5. levanta todo y avisa cuando la página responde.

**Mientras los cambios del lanzamiento no estén integrados en `main`**, instala desde sus ramas:

```bash
sudo DOMINIO=tudominio.com \
  RAMA_API=lanzamiento/en-vivo \
  REPO_WEB=https://github.com/a20196148-beep/sorteos-web.git RAMA_WEB=lanzamiento/en-vivo \
  bash instalar.sh
```

Si descargas `instalar.sh` desde `main` antes de integrar esta rama, todavía no existe. Bájalo de la rama `despliegue/produccion`.

## Paso 4. Tu cuenta de administrador

1. Regístrate en `https://tudominio.com` con tu correo y una clave fuerte.
2. En el VPS, ejecuta:

   ```bash
   sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/hacer-admin.sh tu_correo@dominio.com
   ```

3. Cierra sesión y vuelve a entrar. Ya ves el panel y **En vivo**.

## Día a día

| Quiero… | Comando (en el VPS) |
|---|---|
| Actualizar a lo último de las ramas | `sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/actualizar.sh` |
| Deshacer la última actualización | `sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/volver-atras.sh` |
| Restaurar una copia | `sudo bash /opt/lecherazos/sorteos-api/scripts/servidor/restaurar.sh respaldos/base-AAAA-MM-DD-HHMM.dump` |
| Ver si todo está sano | `cd /opt/lecherazos/sorteos-api && sudo docker compose -f docker-compose.prod.yml ps` |
| Ver errores de la API | `cd /opt/lecherazos/sorteos-api && sudo docker compose -f docker-compose.prod.yml logs --tail 100 api` |

- **Cuándo actualizar:** `actualizar.sh` reinicia la API y la web y corta la sala unos segundos. **No actualices durante un LIVE.**
- **Las copias quedan en `/opt/lecherazos/sorteos-api/respaldos`:** una de la base (`.dump`) y otra de las imágenes y comprobantes (`.tgz`) cada día, más una justo antes de cada actualización. Se guardan 14 días. Bájalas de vez en cuando a otra máquina, por ejemplo con `scp`: si el VPS se pierde, se pierden con él.

## Lo que ya se probó

En Docker, en una PC, con la misma `docker-compose.prod.yml`:
- la pila arranca sana;
- la web solo responde desde el propio servidor;
- la primera copia se crea sola;
- borrar un registro y restaurar la copia lo recupera;
- el paso a administrador funciona.

Falta probar el túnel con nombre real: hace falta el token de tu dominio.

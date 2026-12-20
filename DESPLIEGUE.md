# Despliegue con Docker Compose

Esta carpeta (`sorteos-api/`) y `../sorteos-web` deben estar una junto a la otra.

## 1. Preparar variables

```powershell
copy .env.example .env
```

Edita `.env`: `DB_PASSWORD`, `JWT_SECRET` (aleatorio, largo), credenciales de Gmail y las URLs públicas.

## 2. Levantar

```powershell
docker compose up -d --build
```

- Web: `http://localhost:8081`
- API: `http://localhost:8080/api/test` debe responder `{"mensaje":"Servidor funcionando"}`

Las imágenes subidas se guardan en el volumen `uploads`; la base de datos, en `pgdata`. Ninguno se borra al reiniciar.

## 3. Crear el administrador

Regístrate desde la web y luego, en PostgreSQL:

```sql
UPDATE usuarios SET rol = 'ADMIN' WHERE correo = 'tu_correo@dominio.com';
```

## 4. Antes de publicar en internet

- Pon un dominio con HTTPS delante (Caddy, Nginx o el proveedor). Actualiza `PUBLIC_WEB_URL` y `PUBLIC_API_URL` y vuelve a construir la web.
- Las imágenes siguen en el disco del servidor. Si cambias de servidor, copia el volumen `uploads`, o migra a un almacenamiento externo.
- Haz copias de seguridad de PostgreSQL (`pg_dump`) de forma periódica.
- Revisa con un abogado los requisitos y las bases legales de los sorteos en tu país.

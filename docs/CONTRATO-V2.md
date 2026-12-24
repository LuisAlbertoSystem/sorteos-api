# Contrato de la API v2 (Lecherazos)

Este archivo es la fuente de verdad entre `sorteos-api` y `sorteos-web`. Si algo cambia, cámbialo aquí primero.

Convenciones: JSON, fechas ISO-8601 sin zona (hora de Lima, como hoy; la API fija la zona `America/Lima` también dentro de Docker), dinero en `BigDecimal` con 2 decimales.

## Errores

Todas las respuestas de error tienen la forma `{ "mensaje": string, "campos"?: { [campo]: mensaje } }`.

| Situación | Código |
|---|---|
| Validación (`@Valid`), regla de negocio | 400 |
| Sin sesión o token inválido | 401 (JSON, nunca HTML) |
| Sin permiso / recurso de otro | 403 |
| No existe | 404 |
| Conflicto (número tomado, correo repetido, código ya usado, integridad BD) | 409 |
| Servicio externo (faro) no disponible | 503 |
| Límite de peticiones | 429 (cabecera `Retry-After` en segundos) |
| Error inesperado | 500 con `"Ocurrió un error inesperado"` (el detalle solo al log) |

## Sesión

- `POST /api/login` `{correo, password}` → `{token, correo, rol, nombre}`. El correo se compara sin mayúsculas.
- El JWT lleva `sub`=correo, `rol`, `v`=versión de token del usuario. Cambiar o recuperar contraseña incrementa la versión y deja inválidos los tokens anteriores.
- `POST /api/usuarios` (registro público) `{nombre, correo, telefono?, password, aceptaTerminos:true}`. Sin `aceptaTerminos=true` → 400 «Debes aceptar las bases y confirmar que eres mayor de 18 años». Guarda `terminosAceptadosEn`.
- `UsuarioDTO` = `{id, nombre, correo, telefono, rol}`. `PUT /api/usuarios/{id}` (admin) acepta `{nombre, correo, telefono?}` (sin contraseña; 409 si el correo ya es de otra cuenta; `DELETE` da 409 si la cuenta tiene boletos, devoluciones o ganó un sorteo).
- `GET /api/cuenta` → `UsuarioDTO`. `PUT /api/cuenta` `{nombre, telefono}` → `UsuarioDTO`. `PUT /api/cuenta/password` igual que hoy.
- Recuperación: igual que hoy, con límites (abajo).

## Sorteos

Estados: `ACTIVO → CERRADO → FINALIZADO`, y `CANCELADO` desde ACTIVO o CERRADO.

`SorteoDTO`:
```
id, titulo, descripcion, premio, bases, imagenUrl,
totalNumeros, precioPorNumero, maxPorPersona,
vendidos, reservados, disponibles,          // conteos agregados en BD
estado, metodo ("VERIFICABLE" | "MANUAL"),
fechaSorteo,                                 // fecha anunciada
fechaCierre, rondaFaro, rondaFaroFecha,      // al cerrar ventas
numeroGanador, ganadorNombre,                // ganadorNombre abreviado: "Ana M."
modalidad ("CLASICO" | "LLUVIA"), cantidadGanadores, suplentes,
algoritmo ("lecherazos-v1" | "lecherazos-v2"),  // se fija al cerrar
fechaRealizado,                              // cuándo se calculó el resultado
resultados: [{posicion, numero, nombre, premio}]  // solo en GET /{id} y FINALIZADO; nombre abreviado
```

- `GET /api/sorteos`, `GET /api/sorteos/{id}`: públicos.
- `GET /api/sorteos/{id}/mapa` (público) → `{ total, estados }`. `estados` es un texto de largo `total`; el carácter i es el estado del número i: `D` disponible, `R` reservado (con o sin código), `V` vendido.
- `GET /api/sorteos/{id}/tablero`: se mantiene por compatibilidad.
- `POST /api/sorteos` (admin) `SorteoCreateDTO {titulo, descripcion?, premio?, bases?, totalNumeros, precioPorNumero, maxPorPersona? (1..100, por defecto 10), fechaSorteo?, modalidad? ("CLASICO" por defecto | "LLUVIA"), cantidadGanadores? (1..20), suplentes? (0..10)}`. El clásico siempre queda con 1 ganador y 0 suplentes. La Lluvia, por defecto, 3 premios y 2 suplentes; no puede tener más premios que números (400).
- `PUT /api/sorteos/{id}` (admin): solo en ACTIVO. No se puede cambiar el precio, la modalidad, los premios ni los suplentes si hay números reservados o vendidos (409). Si no se envía `modalidad`, se conserva.
- `POST /api/sorteos/{id}/cerrar` (admin): solo ACTIVO. Si hay pagos reportados sin confirmar → 409 «Confirma o libera los N pagos pendientes antes de cerrar». Libera las reservas sin código y avisa por correo. Si no hay ningún vendido → 400. Congela la lista, calcula `hashParticipantes`, fija `rondaFaro = roundAtOrAfter(ahora + 60 s)` y pasa a CERRADO.
- `POST /api/sorteos/{id}/sortear` (admin): solo CERRADO y solo si la ronda ya se emitió (si no, 409 «La señal del faro llega en N s»). Si el faro no responde o sus servidores se contradicen: 503 con un mensaje (el sorteo sigue CERRADO y se puede reintentar). Además, una tarea programada cada 5 s sortea sola los CERRADO cuya ronda ya pasó. Pasa a FINALIZADO, guarda el ganador y le envía un correo.
- `POST /api/sorteos/{id}/finalizar` `{numeroGanador}` (admin): modo manual, se mantiene. Guarda `metodo=MANUAL`. Solo desde ACTIVO o CERRADO. En la Lluvia de nombres no existe (409): solo se sortea con el faro.
- `POST /api/sorteos/{id}/cancelar`, `DELETE`, `POST /{id}/imagen`: como hoy (cancelar también desde CERRADO).
- `GET /api/sorteos/{id}/verificacion` (público; `numeros`, `hashParticipantes` y `rondaFaro` solo en CERRADO/FINALIZADO, antes vienen `[]`/null) →
```
{ algoritmo: "lecherazos-v1", sorteoId, estado, metodo,
  numeros: [int...],               // números VENDIDOS al cerrar, ascendentes
  hashParticipantes,               // hex
  cadenaFaro: "52db9ba70e0cc0f6eaf7803dd07447a1f5477735fd3f661792ba94600c84e971",
  rondaFaro, rondaFaroFecha,
  aleatoriedad, firma,             // hex, del faro (null hasta sortear)
  intentos, indiceGanador, numeroGanador,
  modalidad, cantidadGanadores, suplentes,
  posiciones: [{posicion, numero, indice, intentos}] }   // solo lecherazos-v2 y FINALIZADO
```

### Algoritmo `lecherazos-v1` (lo recalcula el navegador; tiene que coincidir byte a byte)

1. `texto = "lecherazos-v1|participantes|" + sorteoId + "\n" + numeros.join("\n")` (UTF-8, sin salto final). `hashParticipantes = sha256hex(texto)`.
2. Faro drand quicknet: genesis 1692803367, periodo 3 s. `roundAtOrAfter(t) = ceil((ceil(t_ms/1000) - genesis)/3) + 1`. `aleatoriedad = sha256(firma)`. El servidor comprueba esa igualdad y compara al menos dos endpoints (`https://api.drand.sh`, `https://api2.drand.sh`, `https://drand.cloudflare.com`, ruta `/{cadena}/public/{ronda}`). La firma BLS la verifica el navegador.
3. `N = numeros.length`. Para `intento = 0,1,2…`: `x = HMAC-SHA256(clave = bytes(aleatoriedad), mensaje = "lecherazos-v1|" + sorteoId + "|" + hashParticipantes + "|" + rondaFaro + "|" + intento)` como entero sin signo big-endian de 256 bits. `limite = 2^256 - (2^256 mod N)`. Si `x < limite`, entonces `indice = x mod N` y termina; si no, prueba el siguiente intento. `intentos = intento + 1`.
4. `numeroGanador = numeros[indice]`.

Aclaraciones (implementadas y probadas): `bytes(aleatoriedad)` son los 32 bytes que resultan de **decodificar el hexadecimal** (no los caracteres ASCII). `sha256(firma)` también se calcula sobre los bytes de la firma decodificada. `numeros` va ascendente y sin repetidos. Vector fijo de pruebas: `sorteoId=7`, `numeros=[0,3,5,8,13,21,34,55,89,144]`, `aleatoriedad=9e8c1d6b4a2f0e3c5b7a9d1f2e4c6b8a0d2f4e6c8b1a3d5f7e9c0b2a4d6f8e1c`, `rondaFaro=12345678` → `hashParticipantes=914b37ec43e52cfdfcb569c31452f51175197609bd2e5e9e8faacaba958c7f1d`, `intentos=1`, `indiceGanador=5`, `numeroGanador=21`.

### Algoritmo `lecherazos-v2` (Lluvia de nombres: varias posiciones del mismo sorteo)

1. `texto = "lecherazos-v2|participantes|" + sorteoId + "\n" + numeros.join("\n")`; `hashParticipantes = sha256hex(texto)`. El faro y la aleatoriedad, igual que v1.
2. `restantes = numeros` (ascendentes). Para `k = 1, 2, …, P` con `P = min(cantidadGanadores + suplentes, numeros.length)`: `N = restantes.length`; para `intento = 0,1,2…`: `x = HMAC-SHA256(bytes(aleatoriedad), "lecherazos-v2|" + sorteoId + "|" + hashParticipantes + "|" + rondaFaro + "|" + k + "|" + intento)`, con el mismo rechazo de módulo que v1. `indice = x mod N`, la posición `k` es `restantes[indice]` y se retira de `restantes` antes del paso siguiente.
3. Las posiciones `1..cantidadGanadores` son premios; las siguientes, suplentes (reciben un premio solo si otro no se entrega). Agregar suplentes no cambia los premios: las primeras posiciones son las mismas.
4. El resultado se guarda en `resultados_sorteo`, que la base de datos no deja modificar ni borrar. La posición 1 queda también en `numeroGanador`/`ganadorNombre`.

Vector fijo (comprobado con una implementación independiente en Python): `sorteoId=7`, los mismos `numeros`, `aleatoriedad` y `rondaFaro` que v1, `P=5` → `hashParticipantes=edefeb1cfb295265eac3001c98c617f591c11485c973f91a49d538f602998fe4`, posiciones `(k, indice, numero, intentos)` = `(1,5,21,1) (2,8,144,1) (3,5,34,1) (4,0,0,1) (5,4,55,1)`.

### Sala en vivo (pública, sin cuenta)

- `GET /api/sorteos/{id}/sala?v={visitante}` → `{ sorteoId, titulo, premio, modalidad, estado, cantidadGanadores, suplentes, totalNumeros, vendidos, ahoraMs, rondaFaro, rondaFaroMs, inicioFuncionMs, personas, numeros, gotas: [{nombre, numeros}], resultados: [{posicion, numero, nombre, premio}], espectadores, reacciones: [{id, tipo}] }`. Tiempos en ms desde 1970 (UTC); `ahoraMs` sirve para corregir el reloj del navegador. `gotas` (hasta 400 personas, nombre abreviado y cuántos números tiene) solo cuando la lista está congelada (CERRADO o FINALIZADO). `inicioFuncionMs = fechaRealizado + 3 s`: la función de la lluvia es un guion puro del tiempo transcurrido desde ese instante, así que todos ven lo mismo y quien llega tarde entra en el punto correcto. `v` es un identificador al azar del navegador (`[A-Za-z0-9-]{8,40}`), solo para contar espectadores de los últimos 20 s. Nada de esto se guarda en la base.
- `POST /api/sorteos/{id}/sala/reaccion` `{tipo}` con `tipo` en `aplauso | fuego | corazon | sorpresa | suerte` → 204. Las reacciones de los últimos 8 s vuelven en `reacciones`.

## Boletos

`BoletoDTO` (lo de hoy, más): `expiraEn` (fechaCompra + minutos de reserva, null si no aplica), `fechaReporte`, `tieneComprobante`, `sorteoEstado`, `ganador` (bool; en la Lluvia, cualquier premio), `posicion` (si el número salió), `suplente` (bool).

- `POST /api/boletos/comprar/{sorteoId}`, cuerpo opcional `{cantidad?: int, numeros?: int[]}`. Sin cuerpo, se reserva 1 al azar. Si vienen `numeros`, se reservan exactamente esos y, si alguno no está libre → 409 «El número 23 ya no está disponible». Al azar usa `FOR UPDATE SKIP LOCKED` sobre filas DISPONIBLE (nunca bloquea todo el sorteo). Para evitar condiciones de carrera, bloquea la fila del usuario.
  - Límites: reservados+vendidos del usuario en el sorteo + nuevos ≤ `maxPorPersona` (409 «Puedes tener hasta N números en este sorteo»). Reservas sin código del usuario en todos los sorteos ≤ `app.reserva.max-sin-pagar` (10).
  - Respuesta `CompraResponseDTO {boletoId, numero, sorteoTitulo, monto, boletos:[{id, numero}], total, expiraEn, mensaje}`. `boletoId` y `numero` son los del primer boleto (compatibilidad); `monto` es el precio por número; `total` es el **monto total a pagar** (precio × cantidad de números reservados), no la cantidad.
- `POST /api/boletos/reportar-pago` `{boletoIds: [..], codigoPago}`. Un mismo código sirve para varios números de la misma persona (un solo Yape por el total). Todos tienen que ser del usuario, estar RESERVADO y no tener código. El código: se quitan espacios y se pasa a mayúsculas; debe cumplir `^[A-Z0-9]{6,20}$`. Si ese código ya lo usó otro boleto que no está en esta lista → 409. Guarda `fechaReporte`.
- `POST /api/boletos/{id}/reportar-pago` `{codigoPago}`: se mantiene y llama a lo anterior.
- `POST /api/boletos/comprobante` multipart `archivo` + `boletoIds` (repetido): foto del voucher, del dueño. Se guarda FUERA de la carpeta pública (`app.comprobantes.dir`).
- `GET /api/admin/boletos/{id}/comprobante` (admin): devuelve la imagen.
- `POST /api/admin/pagos/confirmar` `{boletoIds}` y `POST /api/admin/pagos/liberar` `{boletoIds}`: en bloque, con auditoría. Los endpoints de uno en uno se mantienen.
- `GET /api/boletos/pendientes-confirmar` (admin): como hoy, con los campos nuevos.

## Configuración

`GET /api/configuracion` (público) agrega `minutosReserva` y `maxSinPagar`.

## Límites de peticiones (por IP real, detrás de nginx con X-Forwarded-For)

| Acción | Límite |
|---|---|
| login | 30 / 15 min por IP; el bloqueo por correo actual se mantiene |
| registro | 10 / h por IP |
| solicitar-recuperacion | 3 / h por correo y 20 / h por IP |
| confirmar-recuperacion | 20 / h por IP |
| comprar | 20 / 10 min por usuario (cuenta todo intento, también los rechazados) |
| reportar-pago y comprobante | 20 / 10 min por usuario |
| sala en vivo (GET) | 120 / min por IP |
| reacción en la sala | 40 / min por IP |

## Despliegue

nginx (imagen web) sirve la SPA y hace de proxy de `/api/` y `/uploads/` hacia `api:8080`: una sola puerta, el mismo origen y sin CORS en producción. La API no publica su puerto. `VITE_API_ORIGIN` vacío significa el mismo origen.

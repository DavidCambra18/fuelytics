# Configuración de Fuelytics

[Volver al README](../README.md) · [Instalación local](../README.md#instalación-local)

Para una instalación nueva, empieza por la guía de instalación. Si vas a actualizar una instancia, revisa primero la base de datos y los cambios de sesión.

## Variables de entorno

Spring Boot lee el entorno del proceso. Usa [`backend/.env.example`](../backend/.env.example) como referencia para tu terminal, IDE o proveedor de alojamiento. Vite lee `frontend/.env.local` al arrancar o compilar. Puedes crearlo a partir de [`frontend/.env.example`](../frontend/.env.example).

| Variable | Dónde | Uso |
| --- | --- | --- |
| `DB_URL` | API | URL JDBC de PostgreSQL. En local se usa `jdbc:postgresql://localhost:5432/fuelytics`. |
| `DB_USER`, `DB_PASS` | API | Credenciales del usuario de PostgreSQL. Las del [archivo de Compose](../database/docker-compose.yml) son para desarrollo local. |
| `JWT_SECRET` | API | Clave de firma. Los ejemplos del README generan 32 bytes aleatorios codificados en Base64. En producción, guarda una clave estable en el entorno del servidor. |
| `FRONTEND_URL` | API | Origen exacto de la interfaz, con protocolo y puerto si procede, sin rutas ni comodines. |
| `VITE_BACKEND_URL` | Interfaz | Dirección de la API. En local se usa `http://localhost:8080`. |

No guardes credenciales en el repositorio ni en variables `VITE_*`. Sus valores se incluyen en el código público de la interfaz. Para desarrollo por HTTP, utiliza el mismo nombre de host en ambos servicios. Si usas `localhost`, mantenlo en las dos direcciones.

## Base de datos

Docker ejecuta [`schema.sql`](../database/schema.sql) al inicializar un volumen vacío. La API valida el esquema al arrancar. Reiniciar un contenedor existente conserva el volumen y no aplica los cambios posteriores del archivo.

Si actualizas desde la versión anterior de las sesiones, haz una copia de seguridad y aplica [la migración de sesiones](../backend/src/main/resources/db/migrations/2026-12-29-browser-sessions.sql) antes de desplegar la API. El backend incluye el script entre sus recursos, pero no lo ejecuta al arrancar. En el entorno local de Compose, desde la raíz del proyecto, puedes usar PowerShell.

```powershell
Get-Content -Raw backend/src/main/resources/db/migrations/2026-12-29-browser-sessions.sql |
  docker compose -f database/docker-compose.yml exec -T postgres psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics
```

En Bash o Zsh puedes redirigir el mismo archivo a la entrada de `psql`.

```bash
docker compose -f database/docker-compose.yml exec -T postgres \
  psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics \
  < backend/src/main/resources/db/migrations/2026-12-29-browser-sessions.sql
```

La migración crea `browser_sessions` y sus índices si faltan. Las bases nuevas ya los incluyen. Si la base proviene de una versión más antigua, compara también las demás tablas con el esquema actual y aplica solo los cambios pendientes.

### Catálogo de gasolineras

Las bases nuevas incluyen `gas_stations`. En una instalación existente, aplica [la migración del catálogo](../backend/src/main/resources/db/migrations/2026-12-30-gas-stations.sql) una vez antes de actualizar la API. El script crea la tabla y los índices si faltan. En el entorno local de Compose, ejecuta desde la raíz del proyecto uno de estos comandos.

```powershell
Get-Content -Raw backend/src/main/resources/db/migrations/2026-12-30-gas-stations.sql |
  docker compose -f database/docker-compose.yml exec -T postgres psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics -f -
```

```bash
docker compose -f database/docker-compose.yml exec -T postgres \
  psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics -f - \
  < backend/src/main/resources/db/migrations/2026-12-30-gas-stations.sql
```

Al arrancar, la API carga las estaciones activas para que el mapa pueda mostrar los últimos datos guardados. Después descarga el catálogo del Ministerio y repite la consulta cada 30 minutos. La primera importación necesita acceso a la fuente. Puedes verificar el resultado con esta consulta.

```sql
SELECT count(*) AS total, count(*) FILTER (WHERE active) AS activas,
       max(updated_at) AS ultimo_cambio
FROM gas_stations;
```

Cada estación conserva un identificador interno y el `IDEESS` oficial en `external_id`. El campo `name` guarda el rótulo original y `prices` contiene los últimos precios publicados por producto. Las estaciones sin precio para el combustible elegido siguen en la tabla. El mapa filtra las que tienen precio y coordenadas.

La sincronización escribe solo los cambios en una transacción. Si una estación desaparece, queda inactiva y recupera su identificador cuando vuelve. Si falla la descarga, se repite un identificador o falta más del 10 % de las estaciones activas, se conserva el catálogo anterior. La fecha de `ultimo_cambio` solo avanza cuando se modifica alguna fila.

### Gasolineras en el historial de repostajes

En una instalación existente, aplica primero la migración del catálogo y después [la migración de los repostajes](../backend/src/main/resources/db/migrations/2026-12-30-fueling-stations.sql). Ambas se pueden repetir. Las instalaciones nuevas ya incluyen estos cambios en `database/schema.sql`.

```powershell
Get-Content -Raw backend/src/main/resources/db/migrations/2026-12-30-fueling-stations.sql |
  docker compose -f database/docker-compose.yml exec -T postgres psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics -f -
```

```bash
docker compose -f database/docker-compose.yml exec -T postgres \
  psql -X -v ON_ERROR_STOP=1 --single-transaction -U postgres -d fuelytics -f - \
  < backend/src/main/resources/db/migrations/2026-12-30-fueling-stations.sql
```

Los registros anteriores quedan sin estación. Al elegir una del catálogo, el backend guarda la referencia y una copia de su nombre, dirección, municipio y marca reconocida. Si la estación cambia de nombre o se desactiva, el historial conserva los datos originales. Los nombres introducidos a mano y los puntos de recarga solo se guardan en los registros del usuario.

El selector muestra hasta cinco sitios recientes de la cuenta. «Cerca de mí» solicita permiso y utiliza la posición del dispositivo para buscar hasta veinte gasolineras en 25 km. El catálogo del Ministerio no proporciona un directorio de cargadores eléctricos.

La marca empieza oculta. Para compartirla, activa la visibilidad del vehículo, sus repostajes y la marca en **Ajustes → Privacidad**. La API pública solo devuelve la marca de la lista admitida. No devuelve el identificador de estación, el rótulo, el nombre privado ni la ubicación.

## Sesiones

Al abrir la aplicación, la interfaz consulta `GET /api/users/session`. El navegador envía una cookie HttpOnly y PostgreSQL conserva el hash del identificador de sesión. El servidor comprueba la identidad en cada solicitud autenticada.

| Opción | Valor predeterminado | Configuración |
| --- | --- | --- |
| Cookie al iniciar sesión | Temporal | El navegador recibe una cookie sin fecha de caducidad. |
| Mantener la sesión iniciada | Hasta 30 días | La interfaz envía `X-Fuelytics-Remember: true` al marcar la opción. |
| Duración máxima en el servidor | 30 días | `WEB_SESSION_MAX_DAYS` |
| Caducidad por inactividad | 14 días | `WEB_SESSION_IDLE_DAYS` |
| Token Bearer para clientes de API | 1 hora | `JWT_EXPIRATION_MS` en milisegundos |

Los dos límites del servidor se aplican tanto a las sesiones temporales como a las persistentes. Consultar la sesión o sondear los avisos no prolonga el plazo de inactividad. Si cambias los plazos, actualiza el texto de [acceso](../frontend/src/components/AccountChoices.jsx) y la [política de cookies](../frontend/src/pages/Legal.jsx).

Las solicitudes web con cookie incluyen `X-Fuelytics: web`. En las operaciones autenticadas, `X-Fuelytics-User` indica la cuenta activa para detectar cambios entre pestañas. Al cerrar sesión se revoca el acceso de ese navegador y se elimina su cookie. Al borrar una cuenta se revocan todas sus sesiones.

## Integraciones

### Acceso con Google

Crea un cliente OAuth de tipo aplicación web y autoriza el mismo origen que usas en `FRONTEND_URL`. En local es `http://localhost:5173`. Define `GOOGLE_CLIENT_ID` en el backend y reinícialo. Esta integración no requiere un secreto de cliente.

El componente de identificación se carga al solicitar el acceso con Google. Desde **Ajustes → Cuenta** puedes vincular Google o desvincularlo si dispones de otro método de acceso.

### Correo SMTP

Los mensajes de bienvenida y las solicitudes de amistad se envían mediante SMTP autenticado con STARTTLS. Configura `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_FROM_NAME` y `MAIL_FRONTEND_URL` según el [ejemplo del backend](../backend/.env.example).

`MAIL_USERNAME` identifica la cuenta que autentica el envío y `MAIL_FROM` es el remitente autorizado. Comprueba que el alojamiento permite conexiones SMTP salientes y activa `MAIL_ENABLED=true`. La aplicación funciona con el envío desactivado.

## Privacidad

- **Registro.** Las altas por correo y con Google requieren `termsAccepted: true` en el cuerpo JSON. La API lo valida al crear la cuenta. Las cuentas existentes pueden seguir iniciando sesión.
- **Correo electrónico.** El formulario comprueba la disponibilidad con `POST /api/users/check-email`. La dirección se envía en el cuerpo JSON para evitar incluirla en la URL. La consulta pública devuelve `200` si está libre y `409` si ya está registrada. El registro devuelve `201` al crear la cuenta y rechaza duplicados con `409` aunque el correo estuviera disponible en la consulta previa.
- **Límites de consulta.** Las comprobaciones de correo y de nombre de usuario tienen contadores por IP separados entre sí y del acceso y el registro. Usan `AUTH_LOGIN_MAX_ATTEMPTS` y `AUTH_RATE_LIMIT_WINDOW_MS` (por defecto, 10 consultas por minuto para cada operación).
- **Visibilidad.** Las cuentas nuevas tienen perfil privado. Cada vehículo configura su visibilidad por separado. El perfil público muestra el alias y los datos básicos de los vehículos publicados.
- **Analítica.** Vercel Web Analytics se activa si el usuario acepta en Inicio o en la política de cookies. La elección se guarda durante 180 días y se puede cambiar en cualquier momento. Solo se miden visitas a `/` y `/gas-stations`, sin parámetros ni fragmentos.
- **Ubicación.** El mapa pide permiso al pulsar el control de ubicación. Al buscar gasolineras, la API recibe el centro del mapa, el radio y el combustible elegido.
- **Información legal.** El pie de página y **Ajustes → Legal** enlazan los cuatro documentos. El titular, el correo de contacto y las rutas están en [`legal.js`](../frontend/src/config/legal.js). Los textos están en [`Legal.jsx`](../frontend/src/pages/Legal.jsx).

## Pruebas con PostgreSQL

Las pruebas de [`PostgresIntegrationTest`](../backend/src/test/java/com/fuelytics/backend/service/PostgresIntegrationTest.java) utilizan una base local independiente llamada `fuelytics_test`. Para activarlas, crea esa base y define estas variables antes de ejecutar [la verificación del backend](../README.md#pruebas).

| Variable | Valor |
| --- | --- |
| `FUELYTICS_TEST_DB_URL` | `jdbc:postgresql://127.0.0.1:5432/fuelytics_test` o su equivalente con `localhost` y el puerto local elegido |
| `FUELYTICS_TEST_DB_USER` | Usuario de pruebas con permiso para crear esquemas |
| `FUELYTICS_TEST_DB_PASSWORD` | Contraseña del usuario de pruebas |

La prueba crea un esquema temporal, carga `schema.sql` y elimina ese esquema al terminar. Si la URL no corresponde a una base local de pruebas, la suite de integración se omite.

## Despliegue

1. Revisa las variables de entorno y las migraciones. Utiliza HTTPS en los dos servicios y configura el origen exacto de la interfaz.
2. Despliega la API y, a continuación, la interfaz de la misma versión. Las sesiones del sistema anterior requieren iniciar sesión una vez más.
3. La cookie de producción utiliza `Secure`, `SameSite=None` y `Partitioned`. Para facilitar el acceso en navegadores que bloquean cookies entre sitios, aloja la API y la interfaz bajo el mismo dominio principal, por ejemplo, en subdominios distintos.
4. Comprueba `GET /api/health`, el registro, el acceso con contraseña y con Google si está habilitado, la recarga de la página y el cierre de sesión en otra pestaña.
5. Antes de abrir el servicio al público, revisa el titular, los datos de contacto, los proveedores, las transferencias internacionales y los plazos de conservación, incluidos los registros y las copias de seguridad.

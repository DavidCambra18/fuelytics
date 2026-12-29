# Fuelytics

![Estado](https://img.shields.io/badge/Estado-En%20desarrollo-orange?style=for-the-badge)
![Versión](https://img.shields.io/github/v/release/davidcambra18/fuelytics?style=for-the-badge&color=blue)
[![Licencia MIT](https://img.shields.io/badge/Licencia-MIT-green?style=for-the-badge)](LICENSE)

Aplicación web para llevar el control de tus vehículos, saber cuánto gastas y encontrar dónde repostar al mejor precio.

[Estado del servicio](https://status.davidcambra.com/status/fuelytics) · [Contribuir](CONTRIBUTING.md) · [Issues](https://github.com/DavidCambra18/fuelytics/issues)

## Qué puedes hacer

- Registrar vehículos, repostajes y gastos.
- Consultar consumos, estadísticas y exportar informes PDF.
- Planificar recordatorios y vincularlos con un mantenimiento realizado.
- Gestionar neumáticos y calcular el coste de un viaje.
- Buscar gasolineras en el mapa y comparar precios por combustible.
- Añadir amigos, consultar la clasificación y elegir qué información compartir.

**Tecnologías:** React, Vite y Tailwind CSS en el frontend; Java 17 y Spring Boot en el backend; PostgreSQL como base de datos.

## Requisitos

- Node.js 22.13+.
- Java 17 o posterior. Maven está incluido mediante Maven Wrapper.
- Docker con Docker Compose para levantar PostgreSQL en local.

## Puesta en marcha local

Desde la raíz del proyecto, utiliza terminales separadas para cada servicio.

### 1. Base de datos

```bash
docker compose -f database/docker-compose.yml up -d
```

El esquema se carga solo la primera vez que se crea el volumen. Para una base existente, aplica solo los cambios necesarios de [database/schema.sql](database/schema.sql): el backend valida la estructura, pero no la actualiza automáticamente.

### 2. Backend

Define las variables de [backend/.env.example](backend/.env.example) en tu terminal o IDE. **Spring no carga los archivos `.env` automáticamente.**

Ejemplo para desarrollo local en PowerShell:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/fuelytics"
$env:DB_USER = "postgres"
$env:DB_PASS = "postgres"
$env:FRONTEND_URL = "http://localhost:5173"
$env:JWT_SECRET = "cambia-esta-clave-local-por-una-segura-de-32-bytes-o-mas"
cd backend
.\mvnw.cmd spring-boot:run
```

En Linux o macOS, utiliza `./mvnw` en lugar de `.\mvnw.cmd` y define las variables con tu shell.

### 3. Frontend

```bash
cd frontend
cp .env.example .env.local
npm ci
npm run dev
```

Abre **http://localhost:5173**. La API estará en **http://localhost:8080**; su dirección se configura con `VITE_BACKEND_URL` en `frontend/.env.local`.

### Sesiones y privacidad

Si la base ya existe, ejecuta [la migración de sesiones](database/migrations/2026-12-29-browser-sessions.sql) antes de desplegar la API. Las bases nuevas ya incluyen la tabla en `schema.sql`. A continuación, despliega la API y el frontend. Las sesiones web del sistema anterior requieren iniciar sesión una vez más.

Por defecto, el navegador recibe una cookie de sesión sin fecha de caducidad. Si se marca «Mantener mi sesión iniciada», el frontend envía `X-Fuelytics-Remember: true` y la cookie puede durar hasta 30 días. Con ambos métodos de acceso, el servidor fija un límite de 30 días desde el inicio de sesión (`WEB_SESSION_MAX_DAYS`) y de 14 días sin actividad (`WEB_SESSION_IDLE_DAYS`). Las consultas de sesión y el sondeo de avisos no prolongan ese plazo. Si cambias estos valores, actualiza también los plazos que se muestran en el frontend. Los clientes de API que usan tokens Bearer conservan su propio límite de una hora por defecto (`JWT_EXPIRATION_MS`).

El navegador guarda una cookie HttpOnly y consulta `GET /api/users/session` al abrir la aplicación. PostgreSQL guarda únicamente el hash del identificador de sesión. Al cerrar sesión, el servidor revoca la sesión de ese navegador y elimina su cookie. Al borrar una cuenta se revocan todas sus sesiones web. Si utilizas un dispositivo compartido, cierra sesión al terminar.

Configura `FRONTEND_URL` con el origen exacto del frontend, sin rutas ni comodines. Las solicitudes con cookie requieren la cabecera `X-Fuelytics: web` y las operaciones autenticadas de la interfaz indican la cuenta activa mediante `X-Fuelytics-User`. El servidor comprueba la identidad en la base de datos. Para desarrollo HTTP utiliza localhost o 127.0.0.1 de forma coherente en ambos servicios.

En producción utiliza HTTPS en los dos servicios. Se recomienda que compartan el dominio principal, por ejemplo, mediante un subdominio para la API. La cookie de producción usa Secure, SameSite=None y Partitioned. Si el navegador bloquea las cookies entre sitios y no admite particionamiento, utiliza un despliegue bajo el mismo sitio. Comprueba el acceso por contraseña y con Google, la recarga de la página y el cierre en otra pestaña después de desplegar.

Las cuentas nuevas empiezan con perfil privado. Los vehículos tienen su propia visibilidad. El perfil público solo contiene el alias y los datos básicos de vehículos públicos.

### Información legal

Las páginas públicas están enlazadas en el pie y en **Ajustes → Legal**. El titular, el correo de contacto y las rutas se definen en [legal.js](frontend/src/config/legal.js) y los textos en [Legal.jsx](frontend/src/pages/Legal.jsx).

Antes de publicar, confirma el titular, los proveedores reales, las transferencias internacionales y los plazos de conservación, incluidos los registros y las copias de seguridad.

El alta por correo y el alta con Google requieren `termsAccepted: true` en el cuerpo JSON. La API valida la aceptación al crear la cuenta. Las cuentas existentes pueden seguir iniciando sesión. El formulario y la API deben desplegarse juntos.

La analítica opcional está desactivada hasta que se acepta en Inicio o en la política de cookies. La elección se recuerda en el navegador durante 180 días y se puede cambiar en cualquier momento. Solo se miden visitas a `/` y `/gas-stations`, sin parámetros. El componente de Google se carga al solicitarlo y el permiso de ubicación se pide al pulsar el control del mapa.

## Configuración opcional

**Google:** crea un cliente OAuth de tipo Aplicación web y autoriza el origen exacto del frontend (`http://localhost:5173` en local). Define su identificador en `GOOGLE_CLIENT_ID` y el mismo origen en `FRONTEND_URL`, ambos en el backend, y reinícialo. No se necesita un secreto de cliente. Puedes conectar o desconectar Google desde Ajustes cuando tengas otro método de acceso disponible.

**Correo:** los avisos de bienvenida y solicitudes de amistad utilizan SMTP autenticado con STARTTLS. Configura las variables `MAIL_*` de [backend/.env.example](backend/.env.example) y activa `MAIL_ENABLED=true`. `MAIL_USERNAME` autentica el envío; `MAIL_FROM` es el remitente autorizado. El alojamiento debe permitir conexiones SMTP salientes; el correo puede permanecer desactivado sin impedir el uso de la aplicación.

No incluyas credenciales reales en Git ni en variables `VITE_*`, que son públicas.

## Validación

Backend, desde `backend/`:

```powershell
.\mvnw.cmd verify
```

Frontend, desde `frontend/`:

```bash
npm run lint
npm test
npm run build
```

Estas comprobaciones también se ejecutan en GitHub Actions.

## Estructura y colaboración

| Carpeta | Contenido |
| --- | --- |
| `frontend/` | Interfaz web |
| `backend/` | API REST y pruebas |
| `database/` | Esquema SQL y PostgreSQL local con Docker |

Para colaborar, consulta [CONTRIBUTING.md](CONTRIBUTING.md). Las propuestas y los errores se gestionan mediante issues.

Desarrollado por [David Cambra](https://github.com/DavidCambra18). Licencia [MIT](LICENSE).

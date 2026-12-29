<h1 align="center">
  <a href="https://fuelytics.davidcambra.com/">
    <img src="docs/images/fuelytics.svg" alt="Fuelytics" width="100%">
  </a>
</h1>

<p align="center">
  <strong>¿Cuánto te cuesta recorrer 100 km?</strong><br>
  Registra repostajes, recargas y gastos para ver cómo cambia el consumo de cada vehículo.
</p>

<p align="center">
  <a href="https://github.com/DavidCambra18/fuelytics/actions/workflows/ci.yml"><img src="https://github.com/DavidCambra18/fuelytics/actions/workflows/ci.yml/badge.svg?branch=develop" alt="Pruebas y compilación de develop"></a>&nbsp;
  <a href="https://github.com/DavidCambra18/fuelytics/tags"><img src="https://img.shields.io/github/v/tag/DavidCambra18/fuelytics?label=versi%C3%B3n&amp;labelColor=152734&amp;color=38d8c3" alt="Última versión etiquetada"></a>&nbsp;
  <a href="CHANGELOG.md"><img src="https://img.shields.io/badge/estado-en%20desarrollo-83bdf9?labelColor=152734" alt="En desarrollo"></a>&nbsp;
  <a href="LICENSE"><img src="https://img.shields.io/badge/licencia-MIT-38d8c3?labelColor=152734" alt="Licencia MIT"></a>
</p>

<p align="center">
  <a href="https://fuelytics.davidcambra.com/"><strong>Abrir Fuelytics</strong></a> &nbsp;·&nbsp;
  <a href="https://fuelytics.davidcambra.com/gas-stations">Ver gasolineras</a> &nbsp;·&nbsp;
  <a href="#instalación-local">Instalación local</a> &nbsp;·&nbsp;
  <a href="https://status.davidcambra.com/status/fuelytics">Estado del servicio</a>
</p>

[![Evolución del consumo y resumen del coste por cada 100 km en Fuelytics](docs/images/estadisticas.png)](docs/images/estadisticas.png)

<p align="center"><sub>Ejemplo con datos ficticios de 7.034 km y diez ciclos completos de repostaje.</sub></p>

<details>
<summary><strong>Ver Fuelytics en el móvil</strong> · Repostajes, gastos y calculadora de viaje</summary>

<p align="center">
  <a href="docs/images/repostajes.png"><img src="docs/images/repostajes.png" width="32%" alt="Repostaje con consumo verificado, datos de conducción y nota"></a>
  <a href="docs/images/gastos.png"><img src="docs/images/gastos.png" width="32%" alt="Gráfico del gasto por categoría"></a>
  <a href="docs/images/viaje.png"><img src="docs/images/viaje.png" width="32%" alt="Cálculo del combustible y el coste por persona en un viaje"></a>
</p>

</details>

## Qué puedes hacer

Fuelytics es un proyecto personal y gratuito. Puedes [comparar los precios de las gasolineras de España](https://fuelytics.davidcambra.com/gas-stations) sin registrarte. Con una cuenta, cada vehículo tiene su propio historial.

| Función | Ejemplo de uso |
| --- | --- |
| **Repostajes y recargas** | Compara el consumo entre llenados completos con el que indica el ordenador de a bordo. Añade tiempo de conducción, velocidad media y notas. |
| **Estadísticas** | Filtra por fechas, consulta la evolución del precio y el coste por 100 km, y exporta informes en PDF. |
| **Gastos y mantenimiento** | Desglosa los gastos por categoría, gestiona los neumáticos y vincula cada revisión con su recordatorio. |
| **Viajes** | Estima cuánto combustible necesitas para una ruta y reparte el coste entre los ocupantes. |
| **Comunidad** | Añade amigos y compara consumos. El perfil empieza como privado y eliges qué datos de cada vehículo compartir. |

## Instalación local

| Componente | Tecnologías | Requisitos |
| --- | --- | --- |
| [Interfaz web](frontend/) | React 19, Vite, Tailwind CSS y Chart.js | Node.js 22.13+ (serie 22) o 24+, con npm |
| [API REST](backend/) | Java y Spring Boot 4 | JDK 17 o posterior. El repositorio incluye Maven Wrapper. |
| [Base de datos](database/) | PostgreSQL 15 | Docker con Docker Compose |

### 1. Clona el repositorio e inicia PostgreSQL

```bash
git clone --branch develop https://github.com/DavidCambra18/fuelytics.git
cd fuelytics
docker compose -f database/docker-compose.yml up -d --wait
```

El contenedor carga [el esquema](database/schema.sql) al crear el volumen por primera vez. Si ya tenías una base de datos, revisa [cómo actualizarla](docs/configuracion.md#base-de-datos) antes de iniciar la API.

### 2. Arranca la API

Desde la raíz del repositorio, elige tu terminal. Los ejemplos generan una clave temporal para desarrollo local. Spring lee las variables del entorno y no carga automáticamente archivos `.env`.

<details open>
<summary><strong>Windows · PowerShell</strong></summary>

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/fuelytics"
$env:DB_USER = "postgres"
$env:DB_PASS = "postgres"
$env:FRONTEND_URL = "http://localhost:5173"
$env:JWT_SECRET = node -p "require('node:crypto').randomBytes(32).toString('base64')"
Set-Location backend
.\mvnw.cmd spring-boot:run
```

</details>

<details>
<summary><strong>Linux y macOS · Bash o Zsh</strong></summary>

```bash
export DB_URL=jdbc:postgresql://localhost:5432/fuelytics
export DB_USER=postgres
export DB_PASS=postgres
export FRONTEND_URL=http://localhost:5173
export JWT_SECRET=$(node -p "require('node:crypto').randomBytes(32).toString('base64')")
cd backend
./mvnw spring-boot:run
```

</details>

Comprueba [el estado de la API](http://localhost:8080/api/health). Si el campo `status` vale `ok`, el servidor está listo.

### 3. Abre la aplicación

Abre otra terminal en la raíz del proyecto. Si todavía no tienes `frontend/.env.local`, créalo copiando [`frontend/.env.example`](frontend/.env.example). La variable `VITE_BACKEND_URL` debe apuntar a `http://localhost:8080`.

```bash
cd frontend
npm ci
npm run dev
```

Entra en **[localhost:5173](http://localhost:5173)** y crea una cuenta con tu correo. Para probar el cálculo de consumo, registra un primer llenado completo y otro después de recorrer unos kilómetros. Fuelytics incluirá también los repostajes parciales que hagas entre ambos.

## Configuración y despliegue

El acceso con Google y los avisos por correo son opcionales. La [guía de configuración](docs/configuracion.md) explica cómo activar cada integración y preparar una instalación existente.

- [Esquema y migración de sesiones](docs/configuracion.md#base-de-datos)
- [Duración de las sesiones y cookies](docs/configuracion.md#sesiones)
- [Google y correo SMTP](docs/configuracion.md#integraciones)
- [Privacidad, analítica y textos legales](docs/configuracion.md#privacidad)
- [Comprobaciones antes de publicar](docs/configuracion.md#despliegue)

## Pruebas

[GitHub Actions](.github/workflows/ci.yml) comprueba la API y la interfaz en cada `push` y `pull request`.

| Desde | Comandos |
| --- | --- |
| `frontend/` | `npm run lint`, `npm test` y `npm run build` |
| `backend/` en Windows | `.\mvnw.cmd verify` |
| `backend/` en Linux o macOS | `./mvnw verify` |

Las [pruebas de integración con PostgreSQL](docs/configuracion.md#pruebas-con-postgresql) se activan por separado y requieren una base local de pruebas.

## Colaborar

Para proponer una mejora o informar de un error, [abre una incidencia](https://github.com/DavidCambra18/fuelytics/issues). Si quieres aportar código, consulta la [guía de contribución](CONTRIBUTING.md) y el [historial de cambios](CHANGELOG.md).

Desarrollado por [David Cambra](https://github.com/DavidCambra18) · [Licencia MIT](LICENSE)

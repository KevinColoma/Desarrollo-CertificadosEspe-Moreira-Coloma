# SIGI Certificados - Base Template

Base template for the **certificados** module of SIGI. It keeps the visual shell of the
acuerdos project for local development, while keeping the business module decoupled so it
can be merged into SIGI later.

## Estado actual y cómo continuar

Prototipo académico del módulo de certificados de investigación de la ESPE. El flujo
funcional vigente —portafolio, solicitudes internas y externas, casos administrativos,
revisión, firma simulada, generación y descarga de PDF, notificaciones, dashboard del
director y mejoras de UI— está implementado y validado en el laboratorio H2 sintético
descrito en [docs/GUIA_DEMO_H2.md](docs/GUIA_DEMO_H2.md). El detalle por fases, los
límites y los pendientes institucionales están en
[docs/tesis/estado_actual.md](docs/tesis/estado_actual.md).

### Ejecutar el laboratorio sintético (sin Oracle ni credenciales)

Requisitos: JDK 17 y Node 20. Desde la raíz del repositorio:

```bash
# Terminal 1 — backend H2 en memoria
cd backend && bash ./gradlew --no-daemon syntheticPdfDemo

# Terminal 2 — Angular
cd frontend && npm ci && npm start -- --configuration=synthetic-pdf
```

Abrir `http://127.0.0.1:14206/#/login`. Usa datos sintéticos, H2 temporal y firma
simulada; no es un despliegue institucional. La guía incluye usuarios, recorridos,
notificaciones, dashboard 8/4/4 y puertos alternativos.

### Ejecutar contra Oracle / WSO2

El backend normal no trae credenciales ni valores de conexión. Usa
[backend/.env.example](backend/.env.example) como referencia de las variables
`TESIS_ORACLE_*` (Oracle `TESIS_ESPE`) y `WSO2_*` (autenticación institucional), y
selecciona el perfil `mock` (desarrollo local, `APP_ENV=local`) o `wso2` (SSO). Ver
[backend/README.md](backend/README.md) y
[docs/tesis/procedimiento_validacion_oracle_4c.md](docs/tesis/procedimiento_validacion_oracle_4c.md).

> Los scripts auxiliares y registros históricos del laboratorio H2 aún citan rutas
> `/tmp/opencode` de la máquina de desarrollo. Son evidencias; no afectan la ejecución
> de la aplicación.

## Structure

- `frontend/`: Angular 17 host + `modules/certificados` feature module.
- `backend/`: Spring Boot 3 host + `core` packages for certificados.
- `docker-compose.yml`: legacy Oracle XE 21 database for the template demo.
- `convenciones.md`: project conventions.

## Requirements

- Java 17
- Node.js 20

## Thesis backend: Phase 1

The backend targets the existing Oracle `TESIS_ESPE` V2 schema. See the
[backend README](backend/README.md) for the offline tests and the separately
authorized read-only JDBC test. The Phase 1 workflow does not start the backend
server, provision Oracle through Compose, or run migrations. The template CRUD
is inactive.

## Start the frontend shell

```bash
cd frontend
npm install
npm start
```

Open `http://localhost:4200`.

The login screen is simulated. Available roles:

- Administrador (`ADMIN`)
- Solicitante interno (`INTERNAL_REQUESTER`)
- Solicitante externo (`EXTERNAL_REQUESTER`)

The selected role is stored in the browser and sent to the backend as `X-Mock-Role`.
El flujo funcional vigente se ejecuta con el laboratorio sintético o con el backend
Oracle/WSO2 descritos arriba.

## WSO2 mode

The WSO2 adapter from the acuerdos project is preserved for future SIGI integration.
Activating it is outside Phase 1 and requires separate authorization.

The frontend then uses `angular-oauth2-oidc`; the backend uses opaque token
introspection. When SIGI provides identity and roles, only the adapter configuration
needs to change.

The application never captures or stores the user password. WSO2 handles the
institutional login form; the backend receives the token and resolves the user data.

The WSO2 adapter performs three steps:

1. Redirects the user to the institutional login page.
2. Introspects the access token.
3. Enriches the principal with the configured userinfo endpoint.

The `/api/v1.0/private/me` endpoint then returns `username`, `displayName`, `email` and
`roles`. Roles are read from `roles`, `groups` or `realm_access.roles`.

### Authentication modes

| Mode | Frontend | Backend | Use |
|---|---|---|---|
| `mock` | `environment.authMode = 'mock'` | `--spring.profiles.active=mock` | Local development |
| `wso2` | `environment.authMode = 'wso2'` | `--spring.profiles.active=wso2` | Institutional SSO |

The production frontend build uses `environment.prod.ts`, which is configured with
`authMode: 'wso2'`.

### Production checklist

- Set `APP_ENV=production` in the backend environment.
- Run the backend with `--spring.profiles.active=wso2`.
- Set real WSO2 introspection and userinfo values. Do not use `change-me`.
- Review datasource credentials and privileges with the database administrator.
- Set `APP_CORS_ALLOWED_ORIGINS` to the real SIGI frontend origin.
- Build the frontend with `ng build --configuration production`.
- Keep `.env` outside the repository.
- The backend refuses to start if `APP_ENV=production` and the `mock` profile is active.

## Database

The thesis uses the existing 17 tables in `TESIS_ESPE`. The SQL under
`database/referencia/` documents that model. `CERTIFICADOS.CERTIFICATE` and
`CERTIFICADOS.SEQ_CERTIFICATE` belong to the historical template.

## Integration boundary

- `frontend/src/app/modules/certificados` is the deliverable module.
- `backend/src/main/java/ec/edu/espe/sigi/certificates/core` is the deliverable backend module.
- The host (`layout`, login host, security standalone) is for local development and is not
  meant to be copied into SIGI.
- See `docs/adr/ADR-001-host-module-boundary.md`.

## Conventions

All code, identifiers, database objects, API paths, JSON fields, logs and commits are in
English. Comments and user-facing text are in Spanish. Files start with a short context
header in Spanish.

## Security note

`npm audit` reports known advisories inherited from Angular 17. SIGI currently requires
Angular 17, so the base template keeps that version. The application does not use SSR,
i18n or user-controlled SVG/HTML rendering, which reduces exposure to several of those
advisories. Before production, plan the Angular/PrimeNG upgrade with SIGI and keep
`npm audit --omit=dev` in CI.

Never commit `.env`, real Oracle credentials or WSO2 secrets.

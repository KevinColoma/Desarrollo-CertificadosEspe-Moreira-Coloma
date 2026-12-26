# SIGI Certificados - Base Template

Base template for the **certificados** module of SIGI. It keeps the visual shell of the
acuerdos project for local development, while keeping the business module decoupled so it
can be merged into SIGI later.

## Structure

- `frontend/`: Angular 17 host + `modules/certificados` feature module.
- `backend/`: Spring Boot 3 host + `core` packages for certificados.
- `docker-compose.yml`: local Oracle XE 21 database.
- `convenciones.md`: project conventions.

## Requirements

- Java 17
- Node.js 20
- Docker Desktop
- Oracle XE image `gvenzl/oracle-xe:21-slim`

## 1. Start Oracle

```bash
docker compose up -d
docker compose ps
```

The database is ready when the container reports `healthy`.

Local credentials:

- Service: `XEPDB1`
- User: `CERTIFICADOS`
- Password: `CERTIFICADOS`

## 2. Start backend

```bash
cd backend
./gradlew bootRun
```

The backend uses the `mock` profile by default:

- Mock authentication with `X-Mock-User` and `X-Mock-Role` headers.
- Oracle connection from `backend/.env`.
- Flyway creates `CERTIFICADOS.CERTIFICATE` and inserts one sample row.

Useful endpoints:

- `GET http://localhost:8080/actuator/health`
- `GET http://localhost:8080/api/v1.0/private/me`
- `GET http://localhost:8080/api/v1.0/private/certificates`
- `POST http://localhost:8080/api/v1.0/private/certificates`
- `PUT http://localhost:8080/api/v1.0/private/certificates/{id}`
- `DELETE http://localhost:8080/api/v1.0/private/certificates/{id}`

## 3. Start frontend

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
The certificate screen performs a real CRUD against the backend and Oracle.

## WSO2 mode

The real WSO2 integration from the acuerdos project is preserved as a switchable path:

1. Set `environment.authMode = 'wso2'` in the frontend environment.
2. Run the backend with `--spring.profiles.active=wso2`.
3. Configure the WSO2 variables in `backend/.env`.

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
- Set `CERTIFICADOS_DB_*` with the institutional database values.
- Set `APP_CORS_ALLOWED_ORIGINS` to the real SIGI frontend origin.
- Build the frontend with `ng build --configuration production`.
- Keep `.env` outside the repository.
- The backend refuses to start if `APP_ENV=production` and the `mock` profile is active.

## Database

- Schema: `CERTIFICADOS`
- Sample table: `CERTIFICADOS.CERTIFICATE`
- Sequence: `CERTIFICADOS.SEQ_CERTIFICATE`

The sample CRUD exists only to prove the database connection and the full stack flow.
It can be extended or replaced by the real certificate model.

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

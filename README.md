�# SIGI Certificados - Local Module (Oracle + Angular)

Clean local project for the **certificados** module of SIGI. It keeps the visual shell
of the host while keeping the business module decoupled so it can be merged into SIGI
later. The module runs end-to-end against a real local Oracle database (`CERTIFICADOS`
schema) with local credential authentication, RBAC and an administrator panel.

- `frontend/`: Angular 17 host + `modules/certificados` feature module.
- `backend/`: Spring Boot 3 host + `core` packages for certificados.
- `docker-compose.yml`: local Oracle XE 21 (`gvenzl/oracle-xe:21-slim`, compatible with
  the Oracle 19c SQL subset used by the institutional context).
- `convenciones.md`: project conventions (see `docs/adr/ADR-002` for the documented
  Spanish table naming exception).
- `docs/adr/ADR-001-host-module-boundary.md`: host/module boundary.
- `docs/adr/ADR-002-esquema-certificados-en-espanol.md`: `CERTIFICADOS` schema, local
  authentication and admin panel decisions.

## Requirements

- Java 17
- Node.js 20+
- Docker Desktop
- Oracle XE image `gvenzl/oracle-xe:21-slim`

## 1. Start Oracle

```bash
docker compose up -d
docker compose ps
```

The database is ready when the container reports `healthy`. Default local values (also
used by `backend/.env`, which is not versioned):

- Service: `XEPDB1`
- User: `CERTIFICADOS`
- Password: as configured in `docker-compose.yml` / `backend/.env`

## 2. Start backend

```bash
cd backend
cp .env.example .env   # only if .env does not exist; complete local values
./gradlew bootRun
```

The backend starts with the `local` profile (`spring.profiles.active` defaults to
`local` and `AuthModeGuard` rejects local mode in production or non-loopback setups).
On startup:

- Flyway applies `V1__certificados_schema.sql`, `V2__seed_datos_iniciales.sql` and
  `V3__seed_plantilla.sql` on schema `CERTIFICADOS`.
- `LocalSecuritySeeder` loads the active signer image from
  `certificates/preview/assets/firma-director-demo.png` (when the seed BLOB is the
  placeholder) and creates the local accounts with BCrypt if they do not exist.

### Local accounts (development only)

No password is stored in the repository. Initial passwords come from the local
environment (`backend/.env`, not versioned):

- `APP_LOCAL_BOOTSTRAP_ADMIN_PASSWORD` � required to create the initial `admin` account
  (`SUPERADMIN`) if it does not exist. It must satisfy the password policy (8+ chars,
  at least one letter and one digit, without spaces, not containing the username).
- `APP_LOCAL_SEED_DEMO_USERS=true` � optional, default `false`; when enabled it also
  requires `APP_LOCAL_DEMO_PASSWORD`.

| Username | Role | Seeded | Notes |
|---|---|---|---|
| `admin` | `SUPERADMIN` | Always if absent (needs bootstrap password) | Mandatory password change on first login |
| `carlos.andrade` | `DOCENTE` | Only with `APP_LOCAL_SEED_DEMO_USERS=true` | Own portfolio, internal requests, grouped certificates |
| `lucia.salazar` | `DOCENTE` | Optional demo | Own portfolio |
| `andrea.salazar` | `ANALISTA` | Optional demo | Assigned external cases, notifications |
| `diego.cardenas` | `ANALISTA` | Optional demo | Assigned external cases |
| `patricia.cevallos` | `DIRECTOR_INVESTIGACION` | Optional demo | Dashboard, assignment, signature confirmation |
| `sofia.mora` | `RECEPCION` | Optional demo | External case reception |

Every seeded account (including optional demo accounts) requires a password change on
first login. These accounts are for local development only; use real credentials or
disable demo seeding in any shared environment. Deactivating a user or changing its
roles applies on the next request because the security context is reloaded from
`USUARIO`/`PERSONA_ROL`/`ROL_PERMISO` every time. Only a `SUPERADMIN` can assign or
manage `SUPERADMIN` accounts and permissions.

**Local quick access (development only):** the local login screen shows the seeded
accounts and fills username and initial password from the environment on click
(`GET /auth/quick-access`, exposed only by `LocalQuickAccessController` under the
`local` profile). It is enabled by `app.local.quick-access` (true in
`application-local.properties`) and can be disabled with `APP_LOCAL_QUICK_ACCESS=false`
in `backend/.env`. To remove it entirely, delete `LocalQuickAccessController`, its
`/auth/quick-access` permit in `LocalSecurityConfig`, and the `.quick-access` block in
`login.component.*`. Passwords are never stored in the repository.

### Authentication API (local)

- `GET /api/v1.0/auth/csrf` � returns `{headerName, token}` (session cookie required).
- `POST /api/v1.0/auth/login` � body `{username, password}`, header `X-XSRF-TOKEN`;
  rotates the session cookie on success (204).
- `POST /api/v1.0/auth/password` � body `{currentPassword, newPassword}`; mandatory for
  the initial `admin` account and enforces the password policy.
- `DELETE /api/v1.0/auth/session` � logout (204).
- `GET /api/v1.0/private/me` � returns `username`, `displayName`, `email`, `roles`,
  `permissions` and `mustChangePassword`.

Session: cookie `SIGI_SESSION` (`HttpOnly`, `SameSite=Strict`), CSRF header
`X-XSRF-TOKEN`. Failed logins are counted and locked according to
`SEGURIDAD_MAX_INTENTOS` / `SEGURIDAD_BLOQUEO_MINUTOS` in `PARAMETRO_SISTEMA`; every
login/logout/password event is recorded in `AUDITORIA`.

### Domain API (summary)

- Own portfolio and requests: `GET /private/me/participations[/{id}]`,
  `GET|POST /private/me/certificate-requests`,
  `GET /private/me/certificate-requests/{id}`,
  `GET /private/me/certificate-requests/{id}/technical-preview.pdf`,
  `POST /private/me/grouped-certificates/preview|generate`.
- Reception: `GET /private/reception/applicant?identification=...`,
  `POST /private/reception/cases` (header `Idempotency-Key`),
  `GET /private/reception/cases/{caseId}` (same header).
- Administrative cases: `GET /private/administrative-cases`,
  `GET /private/administrative-cases/{caseId}`,
  `POST .../{caseId}/assignment`, `POST .../{caseId}/start-attention`,
  `GET|POST .../{caseId}/requests/{requestId}/reviews`,
  `GET .../certificate.pdf`, `GET .../certificate-preview.pdf`,
  `GET|POST .../{caseId}/requests/{requestId}/clarification`,
  `POST .../{caseId}/close`.
- Director: `GET /private/director/dashboard`,
  `GET /private/director/pending-signatures`,
  `GET /private/director/pending-signatures/{caseId}/requests/{requestId}`,
  `GET /private/director/pending-signatures/{caseId}/requests/{requestId}/preview.pdf`,
  `POST /private/director/cases/{caseId}/requests/{requestId}/signature`.
- Notifications: `GET /private/certificate-notifications`,
  `POST /private/certificate-notifications/{requestId}/read`.

### Administrator panel API (`ADMIN_PANEL` permission)

The panel is organized in tabs: **Resumen** (system KPIs and current state), **Usuarios y
roles** (accounts, Spanish role labels, permissions with detailed help, role creation and
deletion of unassigned roles), **Firmante**, **Plantilla**, **Catálogos**, **Configuración**
(grouped settings in Spanish: security/lockout, documents/formats, flow/notifications),
**Notificaciones**, **Auditoría** (filters by action, user and date range) and **Respaldos**.

- Overview/KPIs: `GET /private/admin/overview`.
- Users/roles: `GET|POST /private/admin/users`,
  `GET /private/admin/users/available-persons?q=...`,
  `PUT /private/admin/users/{id}/roles`,
  `PUT /private/admin/users/{id}/status`,
  `POST /private/admin/users/{id}/reset-password`,
  `GET|POST /private/admin/roles`, `DELETE /private/admin/roles/{id}`
  (`204 No Content`), `GET /private/admin/permissions`,
  `PUT /private/admin/roles/{id}/permissions`.
  `GET /private/admin/roles` includes `assignedPersons` (number of `PERSONA_ROL`
  assignments) per role. A role can be deleted only when it has no assigned
  persons/users and is not `SUPERADMIN`: `404` if the role does not exist and `400`
  when it is `SUPERADMIN` or still has assignments (the message states the count).
  Deleting a role also removes its `ROL_PERMISO` rows and records `ROL_ELIMINADO` in
  `AUDITORIA`. Mutations require the `ADMIN_PANEL` permission and CSRF token.
- Signer: `GET|POST /private/admin/signers`,
  `GET /private/admin/signers/persons?q=...`,
  `POST /private/admin/signers/{id}/deactivate`.
- Template: `GET /private/admin/templates`, `GET /private/admin/templates/{id}`,
  `PUT /private/admin/templates/{id}` (HTML with `{{content}}`, `{{footerNotice}}`,
  `{{identifier}}`, `{{density}}` tokens; no scripts or event handlers).
- Catalogs: `GET /private/admin/catalogs`,
  `POST /private/admin/catalogs/{code}/items`,
  `PUT /private/admin/catalogs/{code}/items/{itemId}`,
  `POST /private/admin/catalogs/{code}/import` (CSV `CODIGO,VALOR[,ORDEN]`).
- System settings: `GET /private/admin/parameters`,
  `PUT /private/admin/parameters/{key}` (validated values; lockout attempts/minutes,
  password length, certificate prefix and grouped limit, external signature requirement,
  notifications and active template apply at runtime without restart).
- Notifications: `GET /private/admin/notifications`.
- Audit: `GET /private/admin/audit?page=&size=&action=&username=&from=&to=`.
- Backups: `GET|POST /private/admin/backups`,
  `GET /private/admin/backups/{id}/download`.

## 3. Start frontend

```bash
cd frontend
npm install
npm start
```

Open `http://localhost:4200`. The dev server proxies `/api` to `http://localhost:8080`.
The login screen uses username and password (local session). If the account requires a
password change, the user is redirected to `/cambiar-clave`; menus and actions are
driven by the permissions returned by `/private/me`. Administrators see the
`Administración` menu entry with tabs for users/roles, signer, template, catalogs,
parameters, notifications, audit and backups.

### Builds and tests

```bash
# backend
cd backend
./gradlew test          # unit tests (90) + JaCoCo report
./gradlew spotbugsMain  # SpotBugs high-confidence analysis
./gradlew build

# frontend
cd frontend
npm run build           # local configuration
npm run build -- --configuration production
npm run lint                                            # Angular ESLint
npx ng test --watch=false --browsers=ChromeHeadlessCI   # 278 specs
```

## Database

- Schema: `CERTIFICADOS` (owned by the application user, created and migrated by Flyway).
- V2 Spanish tables kept by documented exception: `PERSONA`, `ROL`, `PERSONA_ROL`,
  `PROYECTO_INVESTIGACION`, `ACTIVIDAD_CERTIFICABLE`, `ACTIVIDAD_PROYECTO`, `LIBRO`,
  `PUBLICACION`, `GRUPO_INVESTIGACION`, `RED_INVESTIGACION`, `PARTICIPACION`,
  `PARTICIPACION_FUNCION`, `CASO_ADMINISTRATIVO`, `SOLICITUD_CERTIFICADO`,
  `REVISION_ADMINISTRATIVA`, `DIRECTOR_FIRMANTE`, `CERTIFICADO`.
- Module tables: `USUARIO`, `PERMISO`, `ROL_PERMISO`, `AUDITORIA`,
  `NOTIFICACION_LECTURA`, `CONFIRMACION_FIRMA`, `ACLARACION_SOLICITUD`, `RECEPCION_CASO`,
  `CERTIFICADO_GRUPAL`, `CERTIFICADO_GRUPAL_ITEM`, `PROYECTO_DEPARTAMENTO`,
  `PLANTILLA_CERTIFICADO`, `PARAMETRO_SISTEMA`, `CATALOGO`, `CATALOGO_ITEM`, `RESPALDO`.
- `docs/adr/ADR-002-esquema-certificados-en-espanol.md` documents the naming exception.
- Logical backups are generated as ZIP/CSV files under `backend/backups/` (ignored by
  Git) and registered in `RESPALDO`; they exclude `USUARIO.CLAVE_HASH` and are not
  Oracle Data Pump dumps.

## WSO2 mode (reserved for institutional integration)

The WSO2 path from the base template is preserved but disabled by default:

1. Build the frontend with `--configuration wso2` or set
   `environment.authMode = 'wso2'`.
2. Run the backend with `--spring.profiles.active=wso2`.
3. Complete the WSO2 variables in `backend/.env`.

The production build (`environment.prod.ts`) uses `authMode: 'wso2'`. The backend
refuses to start if `APP_ENV=production` and the `local` profile is active.

## Integration boundary

- `frontend/src/app/modules/certificados` is the deliverable module.
- `backend/src/main/java/ec/edu/espe/sigi/certificates/core` is the deliverable backend
  module; `config`/`security` are the local host adapters.
- `TESIS_ESPE` remains the reference model for future read-only integration; the local
  module never queries other schemas.
- See `docs/adr/ADR-001-host-module-boundary.md` and `ADR-002`.

## CI/CD

GitHub Actions workflows live in `.github/workflows` (`ci.yml`, `security.yml`) and
Dependabot in `.github/dependabot.yml`. Branches: `main` (empty production placeholder),
`develop` (integration) and `prototipoH2` (frozen prototype; not triggered). See
`docs/CI_CD.md` for jobs, pinned versions, vulnerability policy, runner requirements and
manual GitHub setup.

## Conventions and security notes

All code, identifiers, API paths, JSON fields, logs and commits are in English;
comments and user-facing text are in Spanish. Files start with a short context header
in Spanish. Never commit `.env`, real credentials or `backend/backups/`. Angular 17 is
required by SIGI; `npm audit` advisories inherited from Angular 17 are tracked by the
institution (see the base template note) and should be reviewed before production.

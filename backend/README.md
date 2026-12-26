# SIGI Certificados - Backend

Spring Boot 3 API for the certificados module on Oracle (`CERTIFICADOS` schema), with
Flyway migrations, local credential authentication (BCrypt, session cookie, CSRF,
lockout, mandatory password change), RBAC and the administrator panel endpoints.

See the repository root `README.md` for setup, accounts, endpoints and architecture
decisions (`docs/adr/ADR-002-esquema-certificados-en-espanol.md`).

## Commands

```bash
cp .env.example .env   # fill local Oracle values once
./gradlew bootRun      # default profile: local (Oracle Docker + Flyway + local auth)
./gradlew test         # unit tests
./gradlew build
```

## Key configuration (environment / `.env`)

- `CERTIFICADOS_DB_HOST`, `CERTIFICADOS_DB_PORT`, `CERTIFICADOS_DB_SERVICE`,
  `CERTIFICADOS_DB_USER`, `CERTIFICADOS_DB_PASSWORD` — Oracle Thin connection.
- `APP_CORS_ALLOWED_ORIGINS` — allowed frontend origins (loopback only in local mode).
- `APP_ENV` — `local` for development; `production` is rejected with the `local` profile.
- `APP_LOCAL_BOOTSTRAP_ADMIN_PASSWORD` — required to seed the initial `admin` account
  (no default password exists in the repository).
- `APP_LOCAL_SEED_DEMO_USERS` (default `false`) and `APP_LOCAL_DEMO_PASSWORD` — optional
  demo accounts; when enabled the password is required. All seeded accounts require a
  password change on first login.
- `APP_BACKUP_DIRECTORY` — local logical backup directory (ignored by Git; backups
  exclude `USUARIO.CLAVE_HASH`).

## Migrations

- `src/main/resources/db/migration/V1__certificados_schema.sql`
- `V2__seed_datos_iniciales.sql`
- `V3__seed_plantilla.sql`

The schema keeps V2 Spanish table names as a documented exception (ADR-002). Flyway is
enabled by default; do not modify applied migrations, add new versions instead.

## WSO2 profile (reserved)

```bash
./gradlew bootRun --args='--spring.profiles.active=wso2'
```

Requires the WSO2 variables in `backend/.env` and the frontend WSO2 environment.

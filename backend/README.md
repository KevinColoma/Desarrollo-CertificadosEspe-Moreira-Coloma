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
./gradlew test         # unit tests (176)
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
- `APP_SIGNER_MASTER_KEY` — optional at startup, required only to attach an electronic
  signature (`.p12`/`.pfx`) to the active signer: base64-encoded 32-byte AES-256 key
  mapped to `app.signature.master-key` in `application.properties`. Generate it with
  `openssl rand -base64 32`; never version the real value.

## Runtime parameters

`NOTIFICACIONES_HABILITADAS` (stored in `PARAMETRO_SISTEMA`, default `true`, editable
from the administration panel) applies to the whole notification flow: when disabled,
no rows are inserted in `NOTIFICACION`, `GET /api/v1.0/private/certificate-notifications`
returns an empty inbox and single/all read operations are no-ops.

## Migrations

- `src/main/resources/db/migration/V1__certificados_schema.sql`
- `V2__seed_datos_iniciales.sql`
- `V3__seed_plantilla.sql`
- `V4__firmante_firma_electronica.sql` — adds the encrypted `.p12` archive and password
  (`P12_*` columns) and the check constraint `CK_DIR_P12_COMPLETO` to `DIRECTOR_FIRMANTE`.
- `V5__notificaciones_y_firmante_grupal.sql` — creates `NOTIFICACION` (per-person inbox
  with idempotency key unique per person, read timestamp, action code, route and
  optional case/request references, index `IX_NOTIF_PERSONA_FECHA`) and adds
  `ID_DIRECTOR_FIRMANTE` (`FK_CERTGRUPO_DIRECTOR`) to `CERTIFICADO_GRUPAL`.

The schema keeps V2 Spanish table names as a documented exception (ADR-002). Flyway is
enabled by default; do not modify applied migrations, add new versions instead.

## Notifications and own certificates

- `GET /api/v1.0/private/certificate-notifications` (any authenticated user) returns
  `{items, total, unread}`; items carry `id`, `kind`, `title`, `message`, `route`,
  `caseId`, `requestId`, `occurredAt` and `read`. `POST .../{id}/read` and
  `POST .../read-all` mark one or all as read.
- Notification codes: `CASE_CREATED`, `CASE_ASSIGNED`, `CASE_STARTED`,
  `PENDING_SIGNATURE`, `REQUEST_OBSERVED`, `REQUEST_DENIED`, `CLARIFICATION_REGISTERED`,
  `SIGNED_CERTIFICATE`, `CASE_CLOSED`, `INTERNAL_CERTIFICATE_ISSUED`,
  `GROUPED_CERTIFICATE_ISSUED`, `ACCOUNT_CREATED`, `ACCOUNT_ROLES_UPDATED`,
  `ACCOUNT_STATUS_UPDATED`, `ACCOUNT_PASSWORD_RESET`.
- Recipients: directors with `ASSIGN_EXTERNAL_CASE`, `CONFIRM_EXTERNAL_SIGNATURE` or
  `VIEW_EXTERNAL_CASES`, the assigned analyst, reception with `REGISTER_EXTERNAL_CASE`
  (copies), the certificate holder for internal/grouped certificates and the affected
  user for account/role changes. The actor is excluded from alerts caused by other
  users' actions; the holder still receives a receipt for their own issued certificates
  and the affected account user receives their account notices. Duplicates are
  prevented with a per-person idempotency key; a concurrent duplicate insert is caught
  as an idempotent no-op. Grouped certificate issuance and its notice commit in the
  same transaction.
- `items` returns at most the latest 100 notices (unread first); `total` is the full
  count for the person and `unread` counts pending notices.
- `GET /api/v1.0/private/me/certificates` lists issued individual and grouped
  certificates for the signed-in holder as a page (`items`, `page`, `size`,
  `totalElements`, `totalPages`) with optional `kind`, `q` and `year` filters;
  `GET /api/v1.0/private/me/grouped-certificates/{id}/pdf` returns a stored grouped PDF.
  Both require `VIEW_OWN_INTERNAL_REQUESTS`. Internal certificate requests remain
  accepted and issue the certificate automatically.
- Dashboard: `GET /api/v1.0/private/director/dashboard?year=&department=` returns
  operational counters, data-quality coverage, project/publication yearly trends and a
  `generatedAt` timestamp; `GET /private/director/pending-signatures` accepts `q`,
  `from`, `to`, `page`, `size`.
- Administrative cases list accepts `q`, `state`, `analystId`, `from`, `to`, `page`,
  `size`; own portfolio accepts `category`, `participationStatus`, `q`, `year`, `sort`,
  `page`, `size`.

## Electronic signature

When the signer recorded in the document has a valid `.p12`, final external and grouped
certificate PDFs are signed with a detached CMS signature (`adbe.pkcs7.detached`,
invisible on the last page). The signer is resolved from
`CERTIFICADO.ID_DIRECTOR_FIRMANTE` for external certificates and
`CERTIFICADO_GRUPAL.ID_DIRECTOR_FIRMANTE` for grouped certificates; if that signer has
no `.p12`, the PDF is delivered without a digital signature and the active signer of
another document is never used. The CMS `signingTime` attribute and the PDF `/M` date
use the document signing/issuance date, not the download time. The `.p12` validity
window is checked against the current time on upload and against the document
signing/issuance date when sealing or regenerating the PDF, so a certificate that was
valid at issuance can still seal later downloads even after its expiry date. Previews
are not signed.
Signing uses BouncyCastle 1.87 (`bcprov-jdk18on`, `bcpkix-jdk18on`) over PDFBox 3.0.8
(provided transitively by `openhtmltopdf-pdfbox` 1.2.4).

## WSO2 profile (reserved)

```bash
./gradlew bootRun --args='--spring.profiles.active=wso2'
```

Requires the WSO2 variables in `backend/.env` and the frontend WSO2 environment.

# ADR-002: CERTIFICADOS schema with Spanish V2 tables and local credential authentication

## Status

Accepted (local prototype migration).

## Context

The project template (`ADR-001`) separates the host from the `certificados` module and
assumes generic English table names inside the `CERTIFICADOS` schema. However, the
institutional V2 data model (`TESIS_ESPE`, 17 tables) is defined in Spanish and the
module must eventually coexist with that model without inventing a second interpretation
of research data. In addition, the previous laboratory prototype depended on H2 in-memory
fixtures, an institutional `SIGI4C_OWNER` read-only schema and alias-based mock sessions,
none of which are part of the clean local project.

The migration requires:

- A single canonical schema owned by the module: `CERTIFICADOS`.
- Oracle database for local development using the Docker image
  `gvenzl/oracle-xe:21-slim` (Oracle XE 21c, compatible with the 19c SQL subset used by
  the institutional context).
- Real local login with credentials (BCrypt), RBAC, lockout, CSRF and mandatory password
  change, leaving WSO2/OIDC as a reserved future profile.
- An administrator panel delivered in the same iteration.

## Decision

1. **Schema and table naming.** The `CERTIFICADOS` schema is the module's canonical
   schema. As a documented exception to the generic English naming convention, the 17
   tables of the V2 model keep their Spanish names and columns (`PERSONA`, `ROL`,
   `PERSONA_ROL`, `PROYECTO_INVESTIGACION`, `ACTIVIDAD_CERTIFICABLE`,
   `ACTIVIDAD_PROYECTO`, `LIBRO`, `PUBLICACION`, `GRUPO_INVESTIGACION`,
   `RED_INVESTIGACION`, `PARTICIPACION`, `PARTICIPACION_FUNCION`,
   `CASO_ADMINISTRATIVO`, `SOLICITUD_CERTIFICADO`, `REVISION_ADMINISTRATIVA`,
   `DIRECTOR_FIRMANTE`, `CERTIFICADO`). Module-owned tables are added in the same schema
   and naming style: `USUARIO`, `PERMISO`, `ROL_PERMISO`, `AUDITORIA`, `NOTIFICACION`,
   `NOTIFICACION_LECTURA`, `CONFIRMACION_FIRMA`, `ACLARACION_SOLICITUD`, `RECEPCION_CASO`,
   `CERTIFICADO_GRUPAL`, `CERTIFICADO_GRUPAL_ITEM`, `PROYECTO_DEPARTAMENTO`,
   `PLANTILLA_CERTIFICADO`, `PARAMETRO_SISTEMA`, `CATALOGO`, `CATALOGO_ITEM`, `RESPALDO`.
   Legacy `DEMO_*` tables and the `SIGI4C_OWNER` schema are not recreated.

2. **Persistence and migrations.** Flyway manages the schema (`V1` schema, `V2` seed data,
   `V3` certificate template seed, `V4` signer electronic signature, `V5` personal
   notifications and grouped-certificate signer reference). The application connects as
   the dedicated `CERTIFICADOS` user described in `.env`, using Oracle Thin JDBC and the
   `XEPDB1` service. Migrations are written with Oracle 19c-compatible SQL; local Oracle
   XE 21c is used only as the developer runtime.

3. **Local authentication and RBAC.** `USUARIO` stores a BCrypt hash linked to `PERSONA`
   (1:1). Roles come from `PERSONA_ROL`/`ROL`; effective permissions come from
   `ROL_PERMISO`/`PERMISO`. The session is cookie-based (`SIGI_SESSION`), CSRF-protected
   with `X-XSRF-TOKEN`, rotated on login, and every request reloads the account state so
   deactivation or permission changes apply immediately. Lockout thresholds, lock
   duration and password length are read from `PARAMETRO_SISTEMA`. The initial `admin`
   account belongs to `SUPERADMIN` and requires a password change on first login.
   `mock` profile, `X-Mock-User`/`X-Mock-Role` headers and `/dev/mock/*` endpoints are
   removed. No initial password is versioned: `admin` requires
   `APP_LOCAL_BOOTSTRAP_ADMIN_PASSWORD`; optional demo accounts require
   `APP_LOCAL_SEED_DEMO_USERS=true` plus `APP_LOCAL_DEMO_PASSWORD`, and every seeded
   account requires a password change on first login. Only `SUPERADMIN` can assign or
   modify `SUPERADMIN` accounts and permissions. Changing the password rotates the
   session identifier. Roles can be deleted only when they have no `PERSONA_ROL`
   assignments, and the `SUPERADMIN` role is never deletable; deleting a role also
   removes its `ROL_PERMISO` rows and is recorded in `AUDITORIA` (`ROL_ELIMINADO`).

4. **Signer, template, catalogues and backups.** `DIRECTOR_FIRMANTE` stores the active
   visual signer (image BLOB) used by PDF generation and, optionally, its PKCS#12
   electronic signature encrypted at rest (AES-GCM with `APP_SIGNER_MASTER_KEY`) for
   detached CMS signing of issued PDFs. Each issued document records its signer:
   `CERTIFICADO.ID_DIRECTOR_FIRMANTE` for external certificates and
   `CERTIFICADO_GRUPAL.ID_DIRECTOR_FIRMANTE` (added by `V5`) for grouped certificates;
   the PDF is signed with that signer's `.p12` and the document signing/issuance date
   (`signingTime` and `/M`), and remains unsigned when that signer has no `.p12`.
   Certificate validity is verified at upload time and, when sealing or regenerating,
   at the document signing/issuance date, so an already expired `.p12` that was valid
   when the document was issued can still seal the regenerated PDF.
   `PLANTILLA_CERTIFICADO` stores the
   active HTML template (token validation required) with a classpath fallback; editing a
   template or the `PLANTILLA_ACTIVA` parameter refreshes the cached template. Catalogues
   (`CATALOGO`/`CATALOGO_ITEM`) support CSV import. Backups are logical ZIP/CSV exports
   stored in the local directory configured by `app.backup.directory` and registered in
   `RESPALDO`; they exclude `USUARIO.CLAVE_HASH` and are not Oracle Data Pump dumps.

5. **Personal notifications and teacher certificate history.** `NOTIFICACION` (added by
   `V5`) stores the per-person inbox with action code, title, message, route, optional
   case/request references, creation/read timestamps and an idempotency key unique per
   person. Any authenticated user reads `GET /private/certificate-notifications`
   (`{items, total, unread}`) and marks one or all as read; `NOTIFICACIONES_HABILITADAS`
   disables notice generation, the inbox and read operations uniformly. Recipients come
   from action permissions (directors, assigned analyst, reception copies, certificate
   holder or affected account user); the actor is excluded from other users' alerts,
   while the holder still receives a receipt for their own issued certificates and the
   affected user receives their own account notices. A concurrent duplicate insert is
   an idempotent no-op and grouped issuance commits with its notice. The teacher UI shows
   **Mis certificados** (backed by `GET /private/me/certificates` and grouped PDF download)
   while internal certificate requests remain accepted and issue certificates
   automatically.

6. **Reserved institutional integration.** `TESIS_ESPE` remains the reference model for
   future read-only integration through views or adapters; the local module never queries
   other schemas. The `wso2` profile and `application-wso2.properties` stay available for
   the later institutional SSO phase. Pending for that phase: map the OAuth2 principal to
   `PERSONA` so `OwnResourceAccess` can resolve the owner for `wso2` mode (today it
   requires `LocalPrincipal`).

## Consequences

- The module runs end-to-end against a real local Oracle database without H2 or demo
  fixtures.
- The Spanish schema exception must be considered in future documentation and scripts;
  `docs/adr/ADR-002` is the authoritative reference for the naming exception.
- Local seed data and demo accounts are intended only for development; `.env` and
  `backend/backups/` are ignored by Git, and the seeded `admin` password must be changed
  at first login.
- Migration compatibility with Oracle 19c must be preserved: avoid 21c-only SQL features.
- When SIGI provides identity and roles, the `USUARIO`/local security adapter can be
  replaced by the WSO2/SIGI adapter without changing the domain services.

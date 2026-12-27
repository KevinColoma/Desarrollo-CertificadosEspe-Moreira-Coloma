# SIGI Certificados - Frontend

Angular 17 host and `modules/certificados` feature module.

See the repository root `README.md` for full setup, local accounts, endpoints and
architecture decisions.

## Commands

```bash
npm install
npm start                                                    # local profile, proxy to :8080
npm run build                                                # local configuration
npm run build -- --configuration production                  # production/WSO2 environment
npm run lint                                                 # Angular ESLint
npx ng test --watch=false --browsers=ChromeHeadlessCI        # unit tests (271 specs)
```

The development server uses `proxy.conf.json` to forward `/api/v1.0` to
`http://localhost:8080`.

## Login and session

- `core/auth/local-session.client.ts` implements the local session: `GET /auth/csrf`,
  `POST /auth/login` with `{username, password}`, `POST /auth/password` for the
  mandatory password change, `DELETE /auth/session` logout and `/private/me` context.
- `core/auth/login` shows the username/password form; `core/auth/change-password`
  (`/cambiar-clave`) is enforced by `AuthGuard` when `/private/me` returns
  `mustChangePassword: true`.
- Menus and actions depend on the permission list returned by `/private/me`; permissions
  are revoked locally on 403 responses and the session expires on 401.
- `components/notification-bell` (rendered by the topbar) is visible for any local
  session and polls `/private/certificate-notifications` every 15 s; it shows the unread
  badge and allows marking one or all notifications as read (`POST .../{id}/read` and
  `POST .../read-all` with a fresh CSRF token).
- `modules/certificados/pages/administration` hosts the administrator panel (users/roles,
  signer, template, catalogs/import, flow parameters, notifications, audit, backups) and
  uses `AdministrationService` + `LocalSessionClient` (fresh CSRF per mutation).
- In the **Usuarios y roles** tab, users and roles are shown in two tables (local users
  and roles & permissions); user creation, role creation/permission editing and role
  deletion happen in modals. The roles table shows the **Personas / usuarios** column
  (`assignedPersons`) and enables the **Eliminar** button only for roles without
  assignments that are not `SUPERADMIN`; deletion asks for confirmation in a dialog
  (`DELETE /private/admin/roles/{id}`) and reloads the role list afterwards.
- In the **Firmante** tab, the active signer can be registered or edited in a modal
  with an existing person or a new one (identification, names, email, department,
  optional teacher ID), position, start date and visible signature image; an electronic
  signature (`.p12`/`.pfx` plus password, with show/hide toggle) can be attached,
  replaced or removed. The table shows whether the signer has an electronic signature
  (holder and expiry date) and only the `ACTIVO` signer can be edited.
- **Plantilla** editing and **Catálogos** item/CSV import forms open in modals.
  **Configuración** exposes a single global "Guardar cambios" / "Descartar cambios" bar
  disabled when there are no pending changes; tables and actions show per-operation
  loading states. Dialogs expose `closeAriaLabel` and restore focus to their trigger,
  and actions/messages include contextual accessible labels.
- Administration tables now include filters and pagination: users (text, status, role,
  pending password change), roles (text), catalogs (code/value, status), notices
  (read/pending, text), backups (status) and audit (page size 20/50/100 and clear
  filters); signers and templates are paginated.
- `pages/director-demo` shows the enriched research dashboard (operational counters,
  data-quality coverage, yearly trends, year/department filters, paginated department
  and year tables) and paginated/filterable pending signatures.
- `pages/administrative-cases` filters by text, state, analyst (director) and reception
  date range with paginated results; `pages/reception` filters and paginates the
  applicant participations, preserving selection across pages and allowing selecting
  all filtered rows.

## Teacher flow (Mis certificados)

- `pages/portfolio-entry` renders `components/my-certificates` for users with
  `VIEW_OWN_INTERNAL_REQUESTS`. It lists issued individual and grouped certificates
  (`GET /private/me/certificates`, paginated with type/text/year filters) with a detail
  modal: individual certificates show the
  technical PDF preview and grouped certificates load
  `GET /private/me/grouped-certificates/{id}/pdf` for preview/download. The former
  internal request list/detail components (`app-internal-request-list`,
  `app-internal-request-detail`) were removed.
- Internal certificate requests remain available from the participation detail
  (`components/participation-request`, shown as «Certificado de esta participación») and
  the backend issues the certificate automatically; no request numbers are shown.
- `pages/participation-portfolio` exposes the certificate selection as a summary button
  that opens a modal with `N participación(es) seleccionada(s)`, the selected list,
  remove/clear actions and generation; the selection is kept while filtering or
  paginating (max 50). The portfolio also supports text and year filters on top of
  category/status in the remote query.
- `pages/administrative-cases` shows the case detail (`/certificados/casos/:caseId`) in a
  modal with loading/error states and focus restoration, while the case list remains
  visible.
- `pages/reception` is labeled **Analista** in the menu, route and page heading; it
  searches applicants by name, cédula, person ID, teacher ID, email or department
  (`GET /private/reception/applicants?q=...`), lets the user pick a candidate, filters
  and paginates the applicant participations and shows the registration result in a modal
  (`openResult`/close and actions) after the case is registered.
- Administration role dialogs use a scrollable inline role checklist inside the modal,
  so the selector stays contained in the dialog and scrolling does not close it.

## Environments

- `environment.ts` / `environment.development.ts`: `authMode: 'local'`.
- `environment.prod.ts` / `environment.wso2.ts`: `authMode: 'wso2'` (reserved for the
  institutional SSO phase).

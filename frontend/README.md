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
npx ng test --watch=false --browsers=ChromeHeadlessCI        # unit tests (276 specs)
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
- `modules/certificados/pages/administration` hosts the administrator panel (users/roles,
  signer, template, catalogs/import, flow parameters, notifications, audit, backups) and
  uses `AdministrationService` + `LocalSessionClient` (fresh CSRF per mutation).
- In the **Usuarios y roles** tab, the roles table shows the **Personas / usuarios**
  column (`assignedPersons`) and enables the **Eliminar** button only for roles without
  assignments that are not `SUPERADMIN`; deletion asks for confirmation in a dialog
  (`DELETE /private/admin/roles/{id}`) and reloads the role list afterwards.

## Environments

- `environment.ts` / `environment.development.ts`: `authMode: 'local'`.
- `environment.prod.ts` / `environment.wso2.ts`: `authMode: 'wso2'` (reserved for the
  institutional SSO phase).

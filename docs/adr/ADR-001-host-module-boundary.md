# ADR-001: Host and module boundary

## Status

Accepted.

## Context

The certificados module must be merged into SIGI later. The visual shell and the local
authentication flow come from the acuerdos project, but they are not part of the business
module. SIGI will provide identity, roles and layout in the future.

## Decision

We separate the project into two boundaries:

- **Host**: Angular layout, login screen, standalone security configuration and local
  configuration. It exists to develop and test the module autonomously.
- **Module**: `frontend/src/app/modules/certificados` and
  `backend/.../core/{controller,dto,mapper,service,repository,model}` plus migrations.

The module must not depend on the host layout. When integrated into SIGI, the host is
discarded and the module is mounted on the SIGI shell and backend.

Authentication is selected by configuration:

- `mock`: explicit local development on loopback. An approved fictional alias
  starts a server-side HTTP session; the host resolves the person and recorded
  roles in Oracle by the catalog's person ID. The legacy `X-Mock-User` and
  `X-Mock-Role` headers are rejected. Mutations of the session require CSRF.
- `wso2`: real opaque token introspection, based on the acuerdos implementation.

## Consequences

- The module can be developed without SIGI.
- The host can be removed without rewriting the module.
- Mock authentication must never be enabled in production.
- Identity and role contracts are represented by the `/private/me` endpoint and can be
  replaced by SIGI later.
- The module makes authorization decisions. Recorded Oracle roles do not grant
  permissions by themselves; Phase 2B enables only the authenticated person's
  own context. Scope checks for business resources belong to their future endpoints.

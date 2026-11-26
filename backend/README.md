# SIGI Certificados - Backend

Java 17 and Spring Boot 3 backend for the certificados module. Phase 1 verified
read-only access to the existing `TESIS_ESPE` V2 schema. Phase 2A adds JPA
queries for registered people and roles. Phase 2B uses those queries for the
local mock session.

## Local verification without Oracle

From `backend/`:

```bash
bash ./gradlew test
```

The ordinary suite excludes the `oracle-read-only` and `oracle-identity-read-only`
tags. The configuration tests load `mock` and `wso2` with no server or external
connections. They verify the three JPA repositories, isolation of the legacy
CRUD, and rejection of the Oracle owner account. The session tests use MockMvc
and a stubbed identity service; they do not connect to Oracle.

## Oracle configuration

Set these variables in the process environment through your approved secret
mechanism. There are no connection defaults; Gradle does not load `.env` files.

| Variable | Value to provide |
|---|---|
| `TESIS_ORACLE_JDBC_URL` | Oracle Thin service URL in the form `jdbc:oracle:thin:@//<host>:<port>/xepdb1`, with no embedded credentials. |
| `TESIS_ORACLE_USERNAME` | A dedicated read-only account distinct from the `TESIS_ESPE` owner. The optional Phase 2A test accepts only `TESIS_APP_RO`. |
| `TESIS_ORACLE_PASSWORD` | Password for that read-only account. |
| `TESIS_ORACLE_EXPECTED_SERVICE` | `xepdb1`, the service verified in DBeaver and the reference for `SYS_CONTEXT('USERENV', 'SERVICE_NAME')`. |
| `TESIS_ORACLE_EXPECTED_PDB` | `XEPDB1`, the PDB verified in DBeaver and the reference for `SYS_CONTEXT('USERENV', 'CON_NAME')`. |

The database administrator must confirm the destination, visibility of the 17
`TESIS_ESPE` tables in `ALL_TABLES`, and read access to `TESIS_ESPE.PERSONA`.
Use an account without DML, DDL, or administrative privileges, including
privileges inherited through roles. This phase neither creates accounts nor
changes grants. Do not use the schema owner or the template account. Hikari's
read-only setting does not enforce Oracle privileges.

The explicitly selected `mock` and `wso2` profiles share the same datasource settings. Flyway is
disabled and its runtime dependencies were removed. Hibernate uses `ddl-auto=none`
and Spring SQL initialization is set to `never`; `SqlInitializationAutoConfiguration`
remains excluded. The reference SQL, historical migrations and demo Compose file
are not part of the verification workflow.

## Phase 2A: identity persistence

The temporary Phase 1 JPA exclusions were removed. `IdentityPersistenceConfig`
limits entity and repository scanning to identity, so the template
`CERTIFICADOS.CERTIFICATE` and its repository are excluded. Keep `template-demo`
inactive. The Oracle dialect is explicit, and Hibernate does not request JDBC
metadata at bootstrap; successful startup does not prove the database is
reachable. The application rejects the Oracle schema owner and known
administrative or template accounts when configuring Hikari.

`IdentityQueryService` resolves a person by ID, identification number or teacher
ID and returns the internal `PersonIdentityDTO`. The role names are returned as
recorded, including an empty list for a person with no roles. The service does
not map roles to security authorities and is not exposed through HTTP.

## Optional Oracle JDBC check

Only run this command after the project owner has explicitly authorized the
connection and the database administrator has confirmed the read-only access and
expected destination. Set all five variables above, then from `backend/` run:

```bash
bash ./gradlew oracleReadOnlyTest
```

The dedicated task reruns on each invocation. The test checks the session user,
service and PDB; matches the 17 expected table names; and executes a zero-row
query against `TESIS_ESPE.PERSONA`. It uses only `SELECT` and does not retrieve
personal records. A missing table name can indicate insufficient metadata
visibility rather than an absent table. On error, confirm the destination or
permissions with the database administrator without running migrations or SQL
write probes. This test does not certify all account privileges, JPA mappings or
business workflows.

## Optional Oracle JPA check — Phase 2A

After separate authorization, use the same five variables and set
`TESIS_ORACLE_USERNAME=TESIS_APP_RO`. From `backend/`:

```bash
bash ./gradlew oracleIdentityReadOnlyTest
```

The test confirms the session account, service and PDB before querying
`TESIS_ESPE`. It needs one existing `PERSONA_ROL` row and verifies the person,
role, composite key and role names returned by the service. It runs only reads,
opens no HTTP port and prints no personal records. Do not insert a fixture if
the schema has no existing association.

## Phase 2B: local mock sessions

The mock backend requires `SPRING_PROFILES_ACTIVE=mock` and `APP_ENV=local`.
It binds to `127.0.0.1` by default, requires a loopback listener, and uses
`TESIS_APP_RO` for Oracle. Do not expose it via a shared proxy or tunnel.

The alias catalog is empty by default. After explicit approval, add only
approved fictional identities to an external properties file. Use one entry
per alias as follows, replacing both placeholders with approved values:

```properties
app.auth.mock.aliases.<approved-alias>=<approved-person-id>
```

Aliases must start with a lowercase ASCII letter and contain at most 64
lowercase letters, digits or hyphens. IDs must be positive `PERSONA.ID_PERSONA`
values. No roles or credentials belong in the catalog. For the session contract
and the authorized Oracle verification steps, see the
[Phase 2B report](../docs/tesis/cierre_fase_2b.md). The unchanged Angular host
still uses the legacy headers and cannot sign in against this backend.

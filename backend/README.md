# SIGI Certificados - Backend

Java 17 and Spring Boot 3 backend for the certificados module. Phase 1 targets the
existing Oracle XE 21c database and its `TESIS_ESPE` V2 schema. The verification
task uses JDBC and does not start Spring Boot or open an HTTP port.

## Local verification without Oracle

From `backend/`:

```bash
bash ./gradlew test
```

The ordinary suite excludes the `oracle-read-only` tag. The configuration tests
load both `mock` and `wso2` settings in a mock servlet context with a fake
datasource. They neither start a server nor contact Oracle or WSO2.

## Oracle configuration

Set these variables in the process environment through your approved secret
mechanism. There are no connection defaults; Gradle does not load `.env` files.

| Variable | Value to provide |
|---|---|
| `TESIS_ORACLE_JDBC_URL` | Oracle Thin service URL in the form `jdbc:oracle:thin:@//<host>:<port>/xepdb1`, with no embedded credentials. |
| `TESIS_ORACLE_USERNAME` | A dedicated read-only account distinct from the `TESIS_ESPE` owner. |
| `TESIS_ORACLE_PASSWORD` | Password for that read-only account. |
| `TESIS_ORACLE_EXPECTED_SERVICE` | `xepdb1`, the service verified in DBeaver and the reference for `SYS_CONTEXT('USERENV', 'SERVICE_NAME')`. |
| `TESIS_ORACLE_EXPECTED_PDB` | `XEPDB1`, the PDB verified in DBeaver and the reference for `SYS_CONTEXT('USERENV', 'CON_NAME')`. |

The database administrator must confirm the destination, visibility of the 17
`TESIS_ESPE` tables in `ALL_TABLES`, and read access to `TESIS_ESPE.PERSONA`.
Use an account without DML, DDL, or administrative privileges, including
privileges inherited through roles. This phase neither creates accounts nor
changes grants. Do not use the schema owner or the template account. Hikari's
read-only setting does not enforce Oracle privileges.

`mock` (the default) and `wso2` share the same datasource settings. Flyway is
disabled and its runtime dependencies were removed. Hibernate uses `ddl-auto=none`
and Spring SQL initialization is set to `never`. The only existing entity
targets the template schema, so the demo CRUD is dormant; do not enable
`template-demo`. The reference SQL and historical migrations are not part of
the verification workflow. The repository's Compose file provisions a separate
demo database and is not needed.

The exclusions of `HibernateJpaAutoConfiguration` and
`JpaRepositoriesAutoConfiguration` are **temporary and limited to Phase 1**.
When the real `TESIS_ESPE` entities and repositories are added, remove those
two exclusions to re-enable JPA. Keep `spring.jpa.hibernate.ddl-auto=none`,
`spring.flyway.enabled=false` and `spring.sql.init.mode=never`, and retain the
exclusion of `SqlInitializationAutoConfiguration`. Re-enabling JPA must not
automatically modify Oracle.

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

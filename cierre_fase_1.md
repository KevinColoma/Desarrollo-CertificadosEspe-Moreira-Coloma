# Informe de cierre — Fase 1: conexión de solo lectura con Oracle

**Estado: fase 1 validada y aprobada para cierre documental.** El responsable de la prueba confirmó que `bash ./gradlew oracleReadOnlyTest` terminó con `BUILD SUCCESSFUL` contra Oracle XE 21c en Docker. Durante el cierre documental no se repitió la conexión.

**Alcance:** se preparó el backend Spring Boot y se verificó la lectura del esquema existente `TESIS_ESPE` V2 mediante una conexión JDBC autorizada. No se inició el servidor Spring Boot, no se ejecutaron migraciones ni ensayos y no se modificaron tablas, datos, cuentas o permisos. No se modificó el frontend ni se inició la fase 2.

## 1. Decisiones técnicas y configuración

| Área | Cambio aplicado | Motivo |
|---|---|---|
| Datasource | Configuración común en `application.properties`. URL, usuario y contraseña provienen de variables de entorno sin valores por defecto. `mock` y `wso2` heredan la misma conexión. | Evita que los perfiles de autenticación apunten por defecto a la base de demostración. |
| Flyway | `spring.flyway.enabled=false`; se retiraron sus dependencias del build y las referencias de configuración a las migraciones de la demo. Se conservaron los scripts. | El esquema V2 ya existe; los scripts empaquetados originalmente pertenecen a `CERTIFICADOS`. |
| JPA y Hibernate | `spring.jpa.hibernate.ddl-auto=none`; se excluyeron `HibernateJpaAutoConfiguration` y `JpaRepositoriesAutoConfiguration` temporalmente, solo para la fase 1. El esquema por defecto es `TESIS_ESPE`. | La única entidad existente mapea explícitamente `CERTIFICADOS.CERTIFICATE`; cambiar el esquema por defecto no corrige ese mapeo. |
| CRUD de ejemplo | El controlador y el servicio quedaron limitados al perfil `template-demo`, que no se activa en el prototipo. | Las rutas de la demo no pueden consultar accidentalmente el esquema anterior. |
| Inicialización SQL | `spring.sql.init.mode=never` y exclusión de `SqlInitializationAutoConfiguration`. | Impide la ejecución de scripts durante el arranque de esta fase. |
| Secretos | Gradle ya no carga `.env`; `.env.example` solo documenta las variables Oracle con valores vacíos. | Las credenciales se proporcionan al entorno del proceso mediante el mecanismo aprobado. |
| Prueba JDBC | Tarea separada `oracleReadOnlyTest`. La suite ordinaria excluye la etiqueta `oracle-read-only` y JUnit requiere una propiedad de activación. | La suite local funciona sin credenciales ni acceso a Oracle. La tarea dedicada no abre un puerto HTTP. |

Hikari está configurado con `read-only=true`. Esa opción no sustituye los permisos de Oracle: la cuenta autorizada debe carecer de permisos de escritura, DDL y administración, incluidos los heredados por roles.

Al incorporar las entidades y los repositorios reales de `TESIS_ESPE`, se retirarán las dos exclusiones de JPA. Se mantendrán `spring.jpa.hibernate.ddl-auto=none`, `spring.flyway.enabled=false` y `spring.sql.init.mode=never`, así como la prohibición de modificar Oracle automáticamente.

## 2. Archivos de la implementación

| Archivo | Cambio |
|---|---|
| `README.md` | Sustituye las instrucciones de arranque y carga de la demo por la referencia al procedimiento de fase 1. |
| `backend/README.md` | Documenta variables, pruebas locales, condiciones de acceso y ejecución de la prueba JDBC. |
| `backend/.env.example` | Documenta las variables Oracle sin valores de conexión. |
| `backend/build.gradle` | Retira Flyway y la carga automática de `.env`; separa la prueba JDBC de la suite ordinaria. |
| `backend/src/main/resources/application.properties` | Centraliza el datasource y declara las protecciones de inicialización. |
| `backend/src/main/resources/application-mock.properties` | Retira la conexión y el esquema de la demo del perfil mock. |
| `backend/src/main/resources/application-wso2.properties` | Retira la conexión y el esquema de la demo del perfil WSO2. |
| `backend/src/main/java/ec/edu/espe/sigi/certificates/CertificatesApplication.java` | Excluye las autoconfiguraciones de Hibernate JPA, repositorios JPA e inicialización SQL. |
| `backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/certificates/CertificateController.java` | Aísla el controlador de la demo. |
| `backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificateService.java` | Aísla el servicio de la demo. |
| `backend/src/test/java/ec/edu/espe/sigi/certificates/OracleConfigurationTest.java` | **Nuevo.** Comprueba ambos perfiles con un datasource simulado, sin red ni servidor HTTP. |
| `backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java` | **Nuevo.** Comprueba opcionalmente sesión, servicio, PDB y acceso de lectura al esquema V2. |
| `docs/tesis/estado_actual.md` | Registra la validación local y JDBC y enlaza el DBML vigente. |

## 3. Pruebas e incidencias

- **Reejecución para el cierre:** desde `backend/`, `bash ./gradlew --offline --no-daemon --rerun-tasks test` terminó en `BUILD SUCCESSFUL`: **4 pruebas aprobadas**, sin fallos ni errores. Dos comprueban la configuración (`mock` y `wso2`) y dos son las pruebas unitarias existentes de `CertificateServiceTest`. La tarea JDBC no formó parte de esta ejecución.
- Las pruebas de configuración verificaron que Flyway no está en el classpath, que no se registran inicializadores SQL, `EntityManagerFactory`, repositorio, servicio ni controlador del CRUD de ejemplo, y que no se solicita conexión al datasource simulado.
- Una comprobación estática contrastó los **17 nombres de tabla** de la prueba JDBC con `database/referencia/esquema_oracle_v2.sql`.
- El primer intento sin red falló por falta del plugin de Spring Boot en la caché de Gradle. Tras resolver las dependencias de compilación, la ejecución final con `--offline` pasó.
- La primera versión de la prueba exigía que no hubiera ninguna interacción con el datasource. Actuator inspecciona el objeto sin conectarse; se corrigió la aserción para comprobar específicamente que no se llama a `getConnection()`.
- **Revisión de secretos:** no se detectaron secretos nuevos en los archivos modificados o nuevos. No hay archivos `.env` versionados ni visibles entre los cambios, y `backend/.env` está excluido por Git. No se leyó su contenido. Los valores de ejemplo de la plantilla que aparecen en el diff histórico no corresponden a la cuenta de lectura.

## 4. Verificación JDBC real

| Comprobación | Resultado confirmado |
|---|---|
| Comando | `bash ./gradlew oracleReadOnlyTest` |
| Resultado de Gradle | `BUILD SUCCESSFUL` |
| Motor | Oracle XE 21c en Docker |
| Usuario de lectura | `TESIS_APP_RO` |
| Servicio / PDB | `xepdb1` / `XEPDB1` |
| Esquema / modelo | `TESIS_ESPE` / [V2 de 17 tablas](docs/tesis/modelo_v2.dbml) |

La prueba verificó el usuario de sesión, el servicio, la PDB y la visibilidad de las 17 tablas esperadas en `ALL_TABLES`. La consulta `SELECT ID_PERSONA FROM TESIS_ESPE.PERSONA WHERE 1 = 0` confirmó el permiso de lectura sobre `PERSONA` sin recuperar datos personales. El resultado no certifica todos los privilegios de la cuenta ni valida mapeos JPA.

### Repetir la verificación

1. Obtener autorización expresa y confirmar con el responsable de Oracle una cuenta de lectura distinta de `TESIS_ESPE`, sin permisos de modificación ni administración. Usar como referencia el destino verificado en DBeaver. No crear cuentas ni cambiar permisos como parte de la prueba.
2. Proporcionar las cinco variables mediante el mecanismo aprobado:

   | Variable | Valor esperado |
   |---|---|
   | `TESIS_ORACLE_JDBC_URL` | URL Oracle Thin por servicio: `jdbc:oracle:thin:@//<host>:<puerto>/xepdb1`, sin credenciales incrustadas. |
   | `TESIS_ORACLE_USERNAME` | `TESIS_APP_RO`, cuenta de lectura usada en la validación. |
   | `TESIS_ORACLE_PASSWORD` | Contraseña de la cuenta, suministrada fuera del repositorio. |
   | `TESIS_ORACLE_EXPECTED_SERVICE` | `xepdb1`, referencia para `SYS_CONTEXT('USERENV', 'SERVICE_NAME')`. |
   | `TESIS_ORACLE_EXPECTED_PDB` | `XEPDB1`, referencia para `SYS_CONTEXT('USERENV', 'CON_NAME')`. |

3. Desde `backend/`, ejecutar `bash ./gradlew oracleReadOnlyTest` solo después de la autorización.
4. Registrar el resultado. La prueba verifica el usuario de sesión, el servicio, la PDB y los 17 nombres del propietario `TESIS_ESPE` en `ALL_TABLES`. Ejecuta `SELECT ID_PERSONA FROM TESIS_ESPE.PERSONA WHERE 1 = 0` para comprobar acceso sin recuperar datos personales. Si falta una tabla en `ALL_TABLES`, puede tratarse de visibilidad insuficiente; se debe contrastar con el responsable de Oracle. No diagnosticar mediante escrituras, migraciones o cambios automáticos de permisos.

## 5. Evidencia Git

Se conserva la instantánea original del árbol de trabajo. La eliminación de `docs/tesis/05_modelo_v2.dbml` que muestra `git diff --stat` corresponde al renombrado de contenido idéntico a [`docs/tesis/modelo_v2.dbml`](docs/tesis/modelo_v2.dbml), ajeno a la fase 1. Se verificó que el archivo vigente y la ruta anterior en `HEAD` coinciden byte a byte (hash Git `3aead091c7ceb2ee5fa6778a1e7cc30fa85260dc`), y que las 17 tablas y los 100 nombres de columna del DBML coinciden con el DDL V2. La nueva ruta aún no estaba rastreada, por lo que no aparece en el resumen original.

El diff detallado se limita a los 13 archivos de la implementación en la fecha de la captura. Las dos pruebas nuevas se incluyen mediante `git diff --no-index` para mostrar su código completo. La evidencia histórica no se regeneró con estas aclaraciones.

### `git diff --stat` — resumen global de archivos rastreados

```text
 README.md                                          |  67 +---
 backend/.env.example                               |  16 +-
 backend/README.md                                  |  61 +++-
 backend/build.gradle                               |  29 +-
 .../sigi/certificates/CertificatesApplication.java |  10 +-
 .../certificates/CertificateController.java        |   2 +
 .../service/certificates/CertificateService.java   |   2 +
 .../src/main/resources/application-mock.properties |  11 +-
 .../src/main/resources/application-wso2.properties |  11 +-
 backend/src/main/resources/application.properties  |  14 +-
 docs/tesis/05_modelo_v2.dbml                       | 369 ---------------------
 docs/tesis/estado_actual.md                        |   9 +-
 12 files changed, 128 insertions(+), 473 deletions(-)
```

### `git diff --stat -- <archivos de fase 1>` — archivos rastreados de la implementación

```text
 README.md                                          | 67 +++++-----------------
 backend/.env.example                               | 16 +++---
 backend/README.md                                  | 61 +++++++++++++++++---
 backend/build.gradle                               | 29 +++++-----
 .../sigi/certificates/CertificatesApplication.java | 10 +++-
 .../certificates/CertificateController.java        |  2 +
 .../service/certificates/CertificateService.java   |  2 +
 .../src/main/resources/application-mock.properties | 11 +---
 .../src/main/resources/application-wso2.properties | 11 +---
 backend/src/main/resources/application.properties  | 14 ++++-
 docs/tesis/estado_actual.md                        |  9 ++-
 11 files changed, 128 insertions(+), 104 deletions(-)
```

### `git diff --no-index --stat /dev/null <prueba>` — archivos nuevos

```text
 .../sigi/certificates/OracleConfigurationTest.java | 75 ++++++++++++++++++++++
 1 file changed, 75 insertions(+)

 .../certificates/OracleReadOnlyConnectionTest.java | 129 +++++++++++++++++++++
 1 file changed, 129 insertions(+)
```

### `git diff -- <archivos de fase 1>` — archivos rastreados de la implementación

```diff
diff --git a/README.md b/README.md
index d5b2cd0..f7b750f 100644
--- a/README.md
+++ b/README.md
@@ -8,54 +8,23 @@ can be merged into SIGI later.
 
 - `frontend/`: Angular 17 host + `modules/certificados` feature module.
 - `backend/`: Spring Boot 3 host + `core` packages for certificados.
-- `docker-compose.yml`: local Oracle XE 21 database.
+- `docker-compose.yml`: legacy Oracle XE 21 database for the template demo.
 - `convenciones.md`: project conventions.
 
 ## Requirements
 
 - Java 17
 - Node.js 20
-- Docker Desktop
-- Oracle XE image `gvenzl/oracle-xe:21-slim`
 
-## 1. Start Oracle
+## Thesis backend: Phase 1
 
-```bash
-docker compose up -d
-docker compose ps
-```
-
-The database is ready when the container reports `healthy`.
-
-Local credentials:
+The backend targets the existing Oracle `TESIS_ESPE` V2 schema. See the
+[backend README](backend/README.md) for the offline tests and the separately
+authorized read-only JDBC test. The Phase 1 workflow does not start the backend
+server, provision Oracle through Compose, or run migrations. The template CRUD
+is inactive.
 
-- Service: `XEPDB1`
-- User: `CERTIFICADOS`
-- Password: `CERTIFICADOS`
-
-## 2. Start backend
-
-```bash
-cd backend
-./gradlew bootRun
-```
-
-The backend uses the `mock` profile by default:
-
-- Mock authentication with `X-Mock-User` and `X-Mock-Role` headers.
-- Oracle connection from `backend/.env`.
-- Flyway creates `CERTIFICADOS.CERTIFICATE` and inserts one sample row.
-
-Useful endpoints:
-
-- `GET http://localhost:8080/actuator/health`
-- `GET http://localhost:8080/api/v1.0/private/me`
-- `GET http://localhost:8080/api/v1.0/private/certificates`
-- `POST http://localhost:8080/api/v1.0/private/certificates`
-- `PUT http://localhost:8080/api/v1.0/private/certificates/{id}`
-- `DELETE http://localhost:8080/api/v1.0/private/certificates/{id}`
-
-## 3. Start frontend
+## Start the frontend shell
 
 ```bash
 cd frontend
@@ -72,15 +41,12 @@ The login screen is simulated. Available roles:
 - Solicitante externo (`EXTERNAL_REQUESTER`)
 
 The selected role is stored in the browser and sent to the backend as `X-Mock-Role`.
-The certificate screen performs a real CRUD against the backend and Oracle.
+The certificate screen is still the template screen; its demo API is inactive.
 
 ## WSO2 mode
 
-The real WSO2 integration from the acuerdos project is preserved as a switchable path:
-
-1. Set `environment.authMode = 'wso2'` in the frontend environment.
-2. Run the backend with `--spring.profiles.active=wso2`.
-3. Configure the WSO2 variables in `backend/.env`.
+The WSO2 adapter from the acuerdos project is preserved for future SIGI integration.
+Activating it is outside Phase 1 and requires separate authorization.
 
 The frontend then uses `angular-oauth2-oidc`; the backend uses opaque token
 introspection. When SIGI provides identity and roles, only the adapter configuration
@@ -113,7 +79,7 @@ The production frontend build uses `environment.prod.ts`, which is configured wi
 - Set `APP_ENV=production` in the backend environment.
 - Run the backend with `--spring.profiles.active=wso2`.
 - Set real WSO2 introspection and userinfo values. Do not use `change-me`.
-- Set `CERTIFICADOS_DB_*` with the institutional database values.
+- Review datasource credentials and privileges with the database administrator.
 - Set `APP_CORS_ALLOWED_ORIGINS` to the real SIGI frontend origin.
 - Build the frontend with `ng build --configuration production`.
 - Keep `.env` outside the repository.
@@ -121,12 +87,9 @@ The production frontend build uses `environment.prod.ts`, which is configured wi
 
 ## Database
 
-- Schema: `CERTIFICADOS`
-- Sample table: `CERTIFICADOS.CERTIFICATE`
-- Sequence: `CERTIFICADOS.SEQ_CERTIFICATE`
-
-The sample CRUD exists only to prove the database connection and the full stack flow.
-It can be extended or replaced by the real certificate model.
+The thesis uses the existing 17 tables in `TESIS_ESPE`. The SQL under
+`database/referencia/` documents that model. `CERTIFICADOS.CERTIFICATE` and
+`CERTIFICADOS.SEQ_CERTIFICATE` belong to the historical template.
 
 ## Integration boundary
 
diff --git a/backend/.env.example b/backend/.env.example
index 95e8b66..83623da 100644
--- a/backend/.env.example
+++ b/backend/.env.example
@@ -1,11 +1,13 @@
-# Copia este archivo como .env y completa los valores locales.
-# No versionar .env ni credenciales reales.
+# Archivo: .env.example. Modulo: certificados.
+# Referencia de variables de entorno; Gradle no carga archivos .env.
+# Proporciona los valores en el entorno del proceso y no versiona secretos.
 
-CERTIFICADOS_DB_HOST=localhost
-CERTIFICADOS_DB_PORT=1521
-CERTIFICADOS_DB_SERVICE=XEPDB1
-CERTIFICADOS_DB_USER=CERTIFICADOS
-CERTIFICADOS_DB_PASSWORD=change-me
+TESIS_ORACLE_JDBC_URL=
+TESIS_ORACLE_USERNAME=
+TESIS_ORACLE_PASSWORD=
+# Solo para la prueba JDBC optativa.
+TESIS_ORACLE_EXPECTED_SERVICE=
+TESIS_ORACLE_EXPECTED_PDB=
 APP_CORS_ALLOWED_ORIGINS=http://localhost:4200
 
 # Perfil wso2
diff --git a/backend/README.md b/backend/README.md
index 8aff205..5053330 100644
--- a/backend/README.md
+++ b/backend/README.md
@@ -1,20 +1,65 @@
 # SIGI Certificados - Backend
 
-Spring Boot 3 API for the certificados module.
+Java 17 and Spring Boot 3 backend for the certificados module. Phase 1 targets the
+existing Oracle XE 21c database and its `TESIS_ESPE` V2 schema. The verification
+task uses JDBC and does not start Spring Boot or open an HTTP port.
 
-See the repository root `README.md` for setup, Oracle, profiles and endpoints.
+## Local verification without Oracle
 
-## Commands
+From `backend/`:
 
 ```bash
-./gradlew bootRun
-./gradlew build
+bash ./gradlew test
 ```
 
-Default profile: `mock` (simulated authentication + local Oracle XE).
+The ordinary suite excludes the `oracle-read-only` tag. The configuration tests
+load both `mock` and `wso2` settings in a mock servlet context with a fake
+datasource. They neither start a server nor contact Oracle or WSO2.
 
-WSO2 profile:
+## Oracle configuration
+
+Set these variables in the process environment through your approved secret
+mechanism. There are no connection defaults; Gradle does not load `.env` files.
+
+| Variable | Value to provide |
+|---|---|
+| `TESIS_ORACLE_JDBC_URL` | Oracle Thin service URL in the form `jdbc:oracle:thin:@//<host>:<port>/<service>`, with no embedded credentials. |
+| `TESIS_ORACLE_USERNAME` | A dedicated read-only account distinct from the `TESIS_ESPE` owner. |
+| `TESIS_ORACLE_PASSWORD` | Password for that read-only account. |
+| `TESIS_ORACLE_EXPECTED_SERVICE` | Required for the JDBC test: the approved value of `SYS_CONTEXT('USERENV', 'SERVICE_NAME')`. It may differ from an alias in the URL. |
+| `TESIS_ORACLE_EXPECTED_PDB` | Required for the JDBC test: the intended PDB name as returned by `SYS_CONTEXT('USERENV', 'CON_NAME')`. |
+
+The database administrator must confirm the destination, visibility of the 17
+`TESIS_ESPE` tables in `ALL_TABLES`, and read access to `TESIS_ESPE.PERSONA`.
+Use an account without DML, DDL, or administrative privileges, including
+privileges inherited through roles. This phase neither creates accounts nor
+changes grants. Do not use the schema owner or the template account. Hikari's
+read-only setting does not enforce Oracle privileges.
+
+`mock` (the default) and `wso2` share the same datasource settings. Flyway is
+disabled and its runtime dependencies were removed. Hibernate uses `ddl-auto=none`
+and Spring SQL initialization is set to `never`. The application also excludes
+Hibernate JPA, Spring Data JPA repositories and SQL initialization from automatic
+configuration during Phase 1. The only existing entity targets the template
+schema, so the demo CRUD is dormant; do not enable `template-demo`. The reference
+SQL and historical migrations are not part of the verification workflow. The
+repository's Compose file provisions a separate demo database and is not needed.
+
+## Optional Oracle JDBC check
+
+Only run this command after the project owner has explicitly authorized the
+connection and the database administrator has confirmed the read-only access and
+expected destination. Set all five variables above, then from `backend/` run:
 
 ```bash
-./gradlew bootRun --args='--spring.profiles.active=wso2'
+bash ./gradlew oracleReadOnlyTest
 ```
+
+The dedicated task reruns on each invocation. The test checks the session user,
+service and PDB; matches the 17 expected table names; and executes a zero-row
+query against `TESIS_ESPE.PERSONA`. It uses only `SELECT` and does not retrieve
+personal records. A missing table name can indicate insufficient metadata
+visibility rather than an absent table. On error, confirm the destination or
+permissions with the database administrator without running migrations or SQL
+write probes. This test does not certify all account privileges, JPA mappings or
+business workflows.
diff --git a/backend/build.gradle b/backend/build.gradle
index 46e8c5e..1ee7ee1 100644
--- a/backend/build.gradle
+++ b/backend/build.gradle
@@ -1,3 +1,5 @@
+// Archivo: build.gradle. Modulo: certificados.
+// Configura el build y separa la prueba Oracle optativa de las pruebas locales.
 plugins {
     id 'java'
     id 'org.springframework.boot' version '3.3.4'
@@ -29,7 +31,6 @@ dependencies {
     implementation 'org.springframework.boot:spring-boot-starter-oauth2-resource-server'
     implementation 'org.springframework.boot:spring-boot-starter-validation'
     implementation 'org.springframework.boot:spring-boot-starter-web'
-    implementation 'org.flywaydb:flyway-core'
     implementation 'org.springdoc:springdoc-openapi-starter-webmvc-ui:2.6.0'
     implementation 'org.mapstruct:mapstruct:1.6.2'
 
@@ -37,7 +38,6 @@ dependencies {
     developmentOnly 'org.springframework.boot:spring-boot-devtools'
 
     runtimeOnly 'com.oracle.database.jdbc:ojdbc11'
-    runtimeOnly 'org.flywaydb:flyway-database-oracle'
     runtimeOnly 'com.nimbusds:oauth2-oidc-sdk:11.10.1'
 
     annotationProcessor 'org.projectlombok:lombok'
@@ -49,18 +49,21 @@ dependencies {
 }
 
 tasks.named('test') {
-    useJUnitPlatform()
+    useJUnitPlatform {
+        excludeTags 'oracle-read-only'
+    }
 }
 
-tasks.named('bootRun') {
-    def envFile = file('.env')
-    if (envFile.exists()) {
-        envFile.readLines().each { line ->
-            line = line.trim()
-            if (line && !line.startsWith('#') && line.contains('=')) {
-                def (key, value) = line.split('=', 2)
-                environment(key.trim(), value.trim())
-            }
-        }
+tasks.register('oracleReadOnlyTest', Test) {
+    group = 'verification'
+    description = 'Checks the authorized Oracle connection without starting the application.'
+    testClassesDirs = sourceSets.test.output.classesDirs
+    classpath = sourceSets.test.runtimeClasspath
+    systemProperty 'tesis.oracle.read-only-test', 'true'
+    // La conexion debe verificarse en cada ejecucion, aunque no haya cambios en el codigo.
+    outputs.upToDateWhen { false }
+    outputs.cacheIf { false }
+    useJUnitPlatform {
+        includeTags 'oracle-read-only'
     }
 }
diff --git a/backend/src/main/java/ec/edu/espe/sigi/certificates/CertificatesApplication.java b/backend/src/main/java/ec/edu/espe/sigi/certificates/CertificatesApplication.java
index 50b8950..17df9f3 100644
--- a/backend/src/main/java/ec/edu/espe/sigi/certificates/CertificatesApplication.java
+++ b/backend/src/main/java/ec/edu/espe/sigi/certificates/CertificatesApplication.java
@@ -8,9 +8,17 @@ package ec.edu.espe.sigi.certificates;
 
 import org.springframework.boot.SpringApplication;
 import org.springframework.boot.autoconfigure.SpringBootApplication;
+import org.springframework.boot.autoconfigure.data.jpa.JpaRepositoriesAutoConfiguration;
+import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
+import org.springframework.boot.autoconfigure.sql.init.SqlInitializationAutoConfiguration;
 
 
-@SpringBootApplication
+// Fase 1: la unica entidad JPA aun pertenece a la demo; Oracle se verifica por JDBC.
+@SpringBootApplication(exclude = {
+        HibernateJpaAutoConfiguration.class,
+        JpaRepositoriesAutoConfiguration.class,
+        SqlInitializationAutoConfiguration.class
+})
 public class CertificatesApplication {
 
     public static void main(String[] args) {
diff --git a/backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/certificates/CertificateController.java b/backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/certificates/CertificateController.java
index 0b27ece..b7d9554 100644
--- a/backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/certificates/CertificateController.java
+++ b/backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/certificates/CertificateController.java
@@ -12,6 +12,7 @@ import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateServic
 import ec.edu.espe.sigi.certificates.utils.ApiConstants;
 import jakarta.validation.Valid;
 import lombok.RequiredArgsConstructor;
+import org.springframework.context.annotation.Profile;
 import org.springframework.http.HttpStatus;
 import org.springframework.http.ResponseEntity;
 import org.springframework.web.bind.annotation.DeleteMapping;
@@ -27,6 +28,7 @@ import java.util.List;
 
 
 @RestController
+@Profile("template-demo")
 @RequestMapping(ApiConstants.API_V1 + ApiConstants.PRIVATE + "/certificates")
 @RequiredArgsConstructor
 public class CertificateController {
diff --git a/backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificateService.java b/backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificateService.java
index e8fca86..d5e9647 100644
--- a/backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificateService.java
+++ b/backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificateService.java
@@ -17,6 +17,7 @@ import ec.edu.espe.sigi.certificates.core.model.certificates.Certificate;
 import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
 import ec.edu.espe.sigi.certificates.security.SecurityUtils;
 import lombok.RequiredArgsConstructor;
+import org.springframework.context.annotation.Profile;
 import org.springframework.stereotype.Service;
 import org.springframework.transaction.annotation.Transactional;
 
@@ -25,6 +26,7 @@ import java.util.List;
 
 
 @Service
+@Profile("template-demo")
 @RequiredArgsConstructor
 @Transactional(readOnly = true)
 public class CertificateService {
diff --git a/backend/src/main/resources/application-mock.properties b/backend/src/main/resources/application-mock.properties
index 6c60463..c161442 100644
--- a/backend/src/main/resources/application-mock.properties
+++ b/backend/src/main/resources/application-mock.properties
@@ -1,13 +1,4 @@
-# Perfil de desarrollo local: autenticacion simulada + Oracle XE en Docker.
+# Perfil de desarrollo local: autenticacion simulada.
 # No usar este perfil en produccion.
 
-spring.datasource.url=jdbc:oracle:thin:@${CERTIFICADOS_DB_HOST:localhost}:${CERTIFICADOS_DB_PORT:1521}/${CERTIFICADOS_DB_SERVICE:XEPDB1}
-spring.datasource.username=${CERTIFICADOS_DB_USER:CERTIFICADOS}
-spring.datasource.password=${CERTIFICADOS_DB_PASSWORD:CERTIFICADOS}
-spring.datasource.driver-class-name=oracle.jdbc.OracleDriver
-
-spring.jpa.properties.hibernate.default_schema=CERTIFICADOS
-spring.flyway.schemas=CERTIFICADOS
-spring.flyway.default-schema=CERTIFICADOS
-
 app.auth.mode=mock
diff --git a/backend/src/main/resources/application-wso2.properties b/backend/src/main/resources/application-wso2.properties
index 514b8b1..d6be27f 100644
--- a/backend/src/main/resources/application-wso2.properties
+++ b/backend/src/main/resources/application-wso2.properties
@@ -1,14 +1,5 @@
 # Perfil WSO2: autenticacion real con tokens opacos.
-# La base de datos sigue siendo la del modulo; cambia por variables de entorno.
-
-spring.datasource.url=jdbc:oracle:thin:@${CERTIFICADOS_DB_HOST:localhost}:${CERTIFICADOS_DB_PORT:1521}/${CERTIFICADOS_DB_SERVICE:XEPDB1}
-spring.datasource.username=${CERTIFICADOS_DB_USER:CERTIFICADOS}
-spring.datasource.password=${CERTIFICADOS_DB_PASSWORD:CERTIFICADOS}
-spring.datasource.driver-class-name=oracle.jdbc.OracleDriver
-
-spring.jpa.properties.hibernate.default_schema=CERTIFICADOS
-spring.flyway.schemas=CERTIFICADOS
-spring.flyway.default-schema=CERTIFICADOS
+# La conexion Oracle se define en la configuracion comun.
 
 spring.security.oauth2.resourceserver.opaquetoken.client-id=${WSO2_INTROSPECTION_CLIENT_ID:introspect}
 spring.security.oauth2.resourceserver.opaquetoken.client-secret=${WSO2_INTROSPECTION_CLIENT_SECRET:change-me}
diff --git a/backend/src/main/resources/application.properties b/backend/src/main/resources/application.properties
index 9ad833e..16562c6 100644
--- a/backend/src/main/resources/application.properties
+++ b/backend/src/main/resources/application.properties
@@ -1,3 +1,6 @@
+# Archivo: application.properties. Modulo: certificados.
+# Configuracion comun del host y del datasource de solo lectura para TESIS_ESPE.
+# Los perfiles de autenticacion no redefinen la conexion Oracle.
 spring.application.name=sigi-certificados-api
 spring.profiles.active=mock
 server.port=8080
@@ -6,14 +9,21 @@ spring.jackson.time-zone=America/Guayaquil
 spring.jackson.locale=es_EC
 spring.jackson.serialization.fail-on-empty-beans=false
 
+spring.datasource.url=${TESIS_ORACLE_JDBC_URL}
+spring.datasource.username=${TESIS_ORACLE_USERNAME}
+spring.datasource.password=${TESIS_ORACLE_PASSWORD}
+spring.datasource.driver-class-name=oracle.jdbc.OracleDriver
+spring.datasource.hikari.read-only=true
+
 spring.jpa.open-in-view=false
 spring.jpa.hibernate.ddl-auto=none
+spring.jpa.properties.hibernate.default_schema=TESIS_ESPE
 spring.jpa.properties.hibernate.format_sql=true
 spring.jpa.show-sql=false
 
-spring.flyway.enabled=true
-spring.flyway.locations=classpath:db/migration
+spring.flyway.enabled=false
 spring.flyway.clean-disabled=true
+spring.sql.init.mode=never
 
 springdoc.api-docs.path=/v3/api-docs
 springdoc.swagger-ui.path=/swagger-ui.html
diff --git a/docs/tesis/estado_actual.md b/docs/tesis/estado_actual.md
index b0f8a22..64f8bd9 100644
--- a/docs/tesis/estado_actual.md
+++ b/docs/tesis/estado_actual.md
@@ -12,6 +12,14 @@
 La base ya fue creada y poblada. No debe recrearse
 ni modificarse automáticamente.
 
+## Avance del backend — Fase 1
+
+- Configuración común del datasource mediante variables de entorno, sin valores de conexión por defecto.
+- Flyway, inicialización SQL y arranque de JPA deshabilitados. El CRUD del esquema de ejemplo queda inactivo.
+- Verificación local con Gradle: cuatro pruebas aprobadas, incluida la comprobación de los perfiles `mock` y `wso2` con un datasource simulado.
+- Prueba JDBC de solo lectura preparada en una tarea optativa. La conexión real está pendiente de autorización expresa y de confirmación del destino y la cuenta de lectura.
+- Instrucciones de verificación en el [README del backend](../../backend/README.md).
+
 ## Funcionalidades verificadas en Oracle
 
 - Consultas de docentes y proyectos.
@@ -70,4 +78,3 @@ todavía no deben ejecutarse.
 
 No presentar decisiones provisionales como requisitos
 institucionales aprobados.
-
```

### `git diff --no-index /dev/null backend/src/test/java/ec/edu/espe/sigi/certificates/OracleConfigurationTest.java`

```diff
diff --git a/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleConfigurationTest.java b/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleConfigurationTest.java
new file mode 100644
index 0000000..8b87598
--- /dev/null
+++ b/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleConfigurationTest.java
@@ -0,0 +1,75 @@
+/**
+ * Archivo: OracleConfigurationTest.java. Modulo: certificados.
+ * Verifica sin red la configuracion efectiva y la ausencia de inicializadores
+ * de base de datos en los perfiles del host.
+ */
+package ec.edu.espe.sigi.certificates;
+
+import ec.edu.espe.sigi.certificates.core.controller.certificates.CertificateController;
+import ec.edu.espe.sigi.certificates.core.repository.certificates.CertificateRepository;
+import ec.edu.espe.sigi.certificates.core.service.certificates.CertificateService;
+import jakarta.persistence.EntityManagerFactory;
+import org.junit.jupiter.params.ParameterizedTest;
+import org.junit.jupiter.params.provider.ValueSource;
+import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
+import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
+import org.springframework.core.env.StandardEnvironment;
+import org.springframework.util.ClassUtils;
+
+import javax.sql.DataSource;
+import java.sql.SQLException;
+
+import static org.assertj.core.api.Assertions.assertThat;
+import static org.mockito.ArgumentMatchers.any;
+import static org.mockito.Mockito.mock;
+import static org.mockito.Mockito.never;
+import static org.mockito.Mockito.verify;
+
+class OracleConfigurationTest {
+
+    @ParameterizedTest
+    @ValueSource(strings = {"mock", "wso2"})
+    void shouldDisableSchemaInitializersAndLegacyCrud(String profile) throws SQLException {
+        DataSource dataSource = mock(DataSource.class);
+        new WebApplicationContextRunner()
+                .withInitializer(context -> {
+                    var sources = context.getEnvironment().getPropertySources();
+                    sources.remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
+                    sources.remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
+                    new ConfigDataApplicationContextInitializer().initialize(context);
+                })
+                .withUserConfiguration(CertificatesApplication.class)
+                .withBean(DataSource.class, () -> dataSource)
+                .withPropertyValues(
+                        "spring.profiles.active=" + profile,
+                        "TESIS_ORACLE_JDBC_URL=jdbc:oracle:thin:@//example.invalid:1521/test",
+                        "TESIS_ORACLE_USERNAME=test_reader",
+                        "TESIS_ORACLE_PASSWORD=test_placeholder"
+                )
+                .run(context -> {
+                    assertThat(context).hasNotFailed();
+                    var environment = context.getEnvironment();
+                    assertThat(environment.getProperty("spring.datasource.url"))
+                            .isEqualTo("jdbc:oracle:thin:@//example.invalid:1521/test");
+                    assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("test_reader");
+                    assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("test_placeholder");
+                    assertThat(environment.getProperty("spring.datasource.hikari.read-only")).isEqualTo("true");
+                    assertThat(environment.getProperty("spring.flyway.enabled")).isEqualTo("false");
+                    assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("none");
+                    assertThat(environment.getProperty("spring.sql.init.mode")).isEqualTo("never");
+                    assertThat(environment.getProperty("spring.jpa.properties.hibernate.default_schema"))
+                            .isEqualTo("TESIS_ESPE");
+
+                    assertThat(ClassUtils.isPresent("org.flywaydb.core.Flyway", context.getClassLoader()))
+                            .isFalse();
+                    assertThat(context).doesNotHaveBean("flyway")
+                            .doesNotHaveBean("dataSourceScriptDatabaseInitializer")
+                            .doesNotHaveBean(EntityManagerFactory.class)
+                            .doesNotHaveBean(CertificateRepository.class)
+                            .doesNotHaveBean(CertificateService.class)
+                            .doesNotHaveBean(CertificateController.class);
+                    verify(dataSource, never()).getConnection();
+                    verify(dataSource, never()).getConnection(any(), any());
+                });
+    }
+}
```

### `git diff --no-index /dev/null backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java`

```diff
diff --git a/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java b/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java
new file mode 100644
index 0000000..c6b06f0
--- /dev/null
+++ b/backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java
@@ -0,0 +1,129 @@
+/**
+ * Archivo: OracleReadOnlyConnectionTest.java. Modulo: certificados.
+ * Comprueba por JDBC el destino y los permisos de lectura sobre el modelo V2.
+ * Solo se habilita mediante la tarea optativa y no inicia Spring Boot.
+ */
+package ec.edu.espe.sigi.certificates;
+
+import org.junit.jupiter.api.Tag;
+import org.junit.jupiter.api.Test;
+import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
+import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
+import org.springframework.core.env.StandardEnvironment;
+
+import java.sql.Connection;
+import java.sql.DriverManager;
+import java.sql.PreparedStatement;
+import java.sql.ResultSet;
+import java.sql.SQLException;
+import java.sql.Statement;
+import java.util.Locale;
+import java.util.Properties;
+import java.util.Set;
+import java.util.TreeSet;
+
+import static org.junit.jupiter.api.Assertions.assertFalse;
+import static org.junit.jupiter.api.Assertions.assertTrue;
+import static org.junit.jupiter.api.Assertions.fail;
+
+@Tag("oracle-read-only")
+@EnabledIfSystemProperty(named = "tesis.oracle.read-only-test", matches = "true")
+class OracleReadOnlyConnectionTest {
+
+    private static final String SCHEMA = "TESIS_ESPE";
+    private static final Set<String> DISALLOWED_USERS = Set.of(SCHEMA, "CERTIFICADOS", "SYS", "SYSTEM");
+    private static final Set<String> EXPECTED_TABLES = Set.of(
+            "ACTIVIDAD_CERTIFICABLE", "ACTIVIDAD_PROYECTO", "CASO_ADMINISTRATIVO",
+            "CERTIFICADO", "DIRECTOR_FIRMANTE", "GRUPO_INVESTIGACION", "LIBRO",
+            "PARTICIPACION", "PARTICIPACION_FUNCION", "PERSONA", "PERSONA_ROL",
+            "PROYECTO_INVESTIGACION", "PUBLICACION", "RED_INVESTIGACION",
+            "REVISION_ADMINISTRATIVA", "ROL", "SOLICITUD_CERTIFICADO"
+    );
+
+    @Test
+    void shouldReachExpectedOraclePdbAndReadV2Schema() {
+        StandardEnvironment environment = new StandardEnvironment();
+        ConfigDataEnvironmentPostProcessor.applyTo(environment);
+
+        String url = requiredSetting(environment, "spring.datasource.url");
+        String username = requiredSetting(environment, "spring.datasource.username");
+        String password = requiredSetting(environment, "spring.datasource.password");
+        String service = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_SERVICE");
+        String pdb = requiredSetting(environment, "TESIS_ORACLE_EXPECTED_PDB");
+
+        assertTrue(url.startsWith("jdbc:oracle:thin:@//"),
+                "Use una URL Oracle Thin por servicio, sin credenciales en la URL.");
+        assertTrue(username.matches("[A-Za-z][A-Za-z0-9_$#]*")
+                        && !DISALLOWED_USERS.contains(username.toUpperCase(Locale.ROOT)),
+                "Use una cuenta de lectura no propietaria y sin privilegios administrativos.");
+        assertFalse("CDB$ROOT".equalsIgnoreCase(pdb) || "PDB$SEED".equalsIgnoreCase(pdb),
+                "El contenedor esperado debe ser la PDB de la tesis.");
+
+        Properties credentials = new Properties();
+        credentials.setProperty("user", username);
+        credentials.setProperty("password", password);
+        credentials.setProperty("oracle.net.CONNECT_TIMEOUT", "5000");
+        credentials.setProperty("oracle.jdbc.ReadTimeout", "10000");
+
+        try (Connection connection = DriverManager.getConnection(url, credentials)) {
+            verifySession(connection, username, service, pdb);
+            verifyVisibleTables(connection);
+            verifyPersonReadAccess(connection);
+        } catch (SQLException exception) {
+            // El mensaje del driver puede contener datos de conexion; solo se muestran codigos.
+            fail("Fallo la comprobacion JDBC de Oracle: SQLState "
+                    + exception.getSQLState() + ", codigo Oracle " + exception.getErrorCode());
+        }
+    }
+
+    private static String requiredSetting(StandardEnvironment environment, String key) {
+        String value;
+        try {
+            value = environment.getRequiredProperty(key);
+        } catch (IllegalArgumentException | IllegalStateException exception) {
+            return fail("Falta configurar " + key + ". Consulte el README del backend.");
+        }
+        assertFalse(value.isBlank(), () -> "El valor de " + key + " no puede estar vacio.");
+        return value;
+    }
+
+    private static void verifySession(Connection connection, String username, String service, String pdb)
+            throws SQLException {
+        try (Statement statement = connection.createStatement();
+             ResultSet result = statement.executeQuery("""
+                     SELECT SYS_CONTEXT('USERENV', 'SESSION_USER'),
+                            SYS_CONTEXT('USERENV', 'SERVICE_NAME'),
+                            SYS_CONTEXT('USERENV', 'CON_NAME')
+                     FROM DUAL
+                     """)) {
+            assertTrue(result.next(), "Oracle no devolvio el contexto de sesion.");
+            assertTrue(username.equalsIgnoreCase(result.getString(1)),
+                    "El usuario efectivo no coincide con la cuenta de lectura configurada.");
+            assertTrue(service.equalsIgnoreCase(result.getString(2)),
+                    "El servicio Oracle no coincide con TESIS_ORACLE_EXPECTED_SERVICE.");
+            assertTrue(pdb.equalsIgnoreCase(result.getString(3)),
+                    "El contenedor no coincide con TESIS_ORACLE_EXPECTED_PDB.");
+        }
+    }
+
+    private static void verifyVisibleTables(Connection connection) throws SQLException {
+        Set<String> missing = new TreeSet<>(EXPECTED_TABLES);
+        try (PreparedStatement statement = connection.prepareStatement(
+                "SELECT TABLE_NAME FROM ALL_TABLES WHERE OWNER = ?")) {
+            statement.setString(1, SCHEMA);
+            try (ResultSet result = statement.executeQuery()) {
+                while (result.next()) {
+                    missing.remove(result.getString(1));
+                }
+            }
+        }
+        assertTrue(missing.isEmpty(), () -> "Tablas V2 no visibles en " + SCHEMA + ": " + missing);
+    }
+
+    private static void verifyPersonReadAccess(Connection connection) throws SQLException {
+        try (Statement statement = connection.createStatement();
+             ResultSet result = statement.executeQuery("SELECT ID_PERSONA FROM TESIS_ESPE.PERSONA WHERE 1 = 0")) {
+            assertFalse(result.next(), "La comprobacion de permisos debe devolver cero filas.");
+        }
+    }
+}
```

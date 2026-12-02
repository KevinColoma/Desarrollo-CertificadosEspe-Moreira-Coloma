# Cierre técnico — Fase 4B: registro interno simulado

**Estado:** Fase 4B implementada y validada manualmente en el entorno aislado Angular + Spring Boot + H2. El alcance es el registro de una solicitud `REGISTRADA` por participación propia en H2 en memoria. El mock habitual mantiene el portafolio y el seguimiento de la [Fase 4A](cierre_fase_4a.md) con `TESIS_APP_RO`. La escritura histórica, la emisión y los PDF quedan fuera de esta fase.

## 1. Arquitectura y persistencia

El flujo es `InternalRequestCommandController` → `InternalRequestCommandService` → `InternalRequestCommandRepository`. El controller valida el cuerpo, devuelve el estado HTTP y reutiliza `InternalRequestResponseDTO`. El servicio obtiene la persona de `OwnResourceAccess`, controla la transacción y reutiliza `InternalRequestMapper`. El repositorio de comandos comprueba la pertenencia, consulta el par e inserta la solicitud; los repositorios JPA del portafolio y del seguimiento siguen siendo de lectura.

El único adaptador de escritura, `H2InternalRequestCommandRepository`, vive en `backend/src/test/java/`. Usa `JdbcTemplate` y un `JdbcTransactionManager` construido con el `EmbeddedDatabase` de pruebas, sin buscar un datasource alternativo. JPA usa el mismo H2 sintético para resolver la sesión y ejecutar los `GET` en ese entorno. La fecha se genera en la zona de negocio del servidor y el DTO devuelve el offset; el cliente no aporta fechas ni estados.

## 2. Configuración aislada y reproducción

`InternalRequestSandbox.Configuration` está fuera del paquete escaneado por la aplicación y se importa explícitamente desde las pruebas o la tarea de demostración. Crea un `jdbc:h2:mem:` con nombre único y carga `backend/src/test/resources/requests/internal-request-sandbox.sql`. `TESIS_ESPE` en este fixture es un esquema **en memoria**, sin relación con el servidor Oracle. Incluye las FK compuestas de pertenencia y vía, `UQ_SOL_PERSONA_PART`, el `CHECK` de estados y la unicidad de certificado por solicitud. El fixture arranca con una interna emitida, una externa y participaciones sin solicitud. Esos datos se descartan al detener el proceso.

Para revisar el flujo local, desde `backend/`:

```bash
bash ./gradlew --offline --no-daemon --console=plain internalRequestSandbox
```

Desde `frontend/`, con Node 20 y las dependencias instaladas:

```bash
npm start -- --configuration local --host 127.0.0.1 --port 14204 --proxy-config proxy.sandbox.conf.json
```

Abrir `http://127.0.0.1:14204/#/login` en un perfil de navegador separado. El proxy de prueba apunta a `127.0.0.1:18084`, el servidor escucha en loopback y usa `SIGI_SANDBOX_SESSION`, una cookie distinta de la del mock habitual. Los alias habilitados en esta demostración son `docente-carlos`, `docente-lucia` y `analista-paula`. Con Carlos, abrir «Libro sintético sin proyecto»: la fila con **inicio no registrado** (`42`) permite ensayar el alta y la fila que empieza el **01/02/2024** (`44`) devuelve conflicto. Después de confirmar el alta, comprobar la solicitud en «Mis solicitudes de certificados» o al recargar. El proyecto sintético en ejecución y el libro sin proyecto no presuponen reglas de elegibilidad.

El proxy de prueba solo selecciona el servidor. La capacidad de registrar depende del ensamblaje del backend y de su sesión; la URL, las cabeceras y Angular no conceden permisos.

## 3. Contrato REST y autorización

En el entorno aislado: `POST /api/v1.0/private/me/certificate-requests`, con `Content-Type: application/json` y un único campo, por ejemplo `{"participationId":42}`. El identificador debe ser un entero positivo de hasta `9 999 999 999`. Se rechazan campos adicionales o repetidos, parámetros de consulta, números representados como texto y JSON con contenido sobrante. `201` incluye `Location` al `GET` de detalle de 4A.

| HTTP | Significado en el entorno aislado |
|---|---|
| `201 Created` | Solicitud confirmada en la base: `REGISTRADA`, sin caso ni certificado. |
| `200 OK` | Solicitud interna del mismo par ya existente; se devuelve su representación vigente, incluido el resumen de certificado si corresponde. |
| `400 Bad Request` | Cuerpo o parámetros inválidos. |
| `401 Unauthorized` | No hay sesión autenticada. |
| `403 Forbidden` | Sesión sin capacidad o token CSRF inválido. |
| `404 Not Found` | Participación ajena o inexistente; se devuelve el mismo mensaje. |
| `409 Conflict` | Hay una solicitud para el par por otra vía. La respuesta no revela el caso. |
| `503 Service Unavailable` | No se pudo confirmar o recuperar la solicitud por un fallo de infraestructura. |

Una violación de integridad ajena a `UQ_SOL_PERSONA_PART` no se interpreta como un reintento válido. Devuelve error genérico sin detalles SQL.

El filtro de sesión vuelve a resolver al actor y sus roles por petición. `CREATE_OWN_INTERNAL_REQUEST` es independiente de los permisos de lectura y se concede a `DOCENTE` únicamente cuando la configuración de pruebas registra el servicio de comandos. Se exige en la ruta y se comprueba de nuevo al obtener al titular en el servicio. El mock normal conserva la denegación del `POST` y no anuncia la capacidad; WSO2 no registra la ruta. Se reutiliza CSRF de la sesión HTTP y el rechazo del alta no redespacha a `/error` en el entorno aislado.

## 4. Transacción, idempotencia y concurrencia

En una transacción `READ_COMMITTED`, el servicio comprueba titularidad y busca por `(ID_PERSONA, ID_PARTICIPACION)` sin filtrar vía ni estado. Si ya hay una interna, devuelve los datos persistidos; si existe una externa, devuelve `409`. Si no hay coincidencia, inserta con `ID_CASO` nulo y relee la fila en la misma transacción. La respuesta HTTP se construye después de que `TransactionTemplate` confirma. Una respuesta perdida puede reintentarse con el mismo `participationId`, sin una clave adicional.

El prechequeo no bloquea la carrera: `UQ_SOL_PERSONA_PART` decide qué inserción prevalece. El adaptador H2 reconoce el SQLSTATE `23505` **y** el nombre exacto del índice que respalda esa restricción. Tras la excepción tipada, la transacción fallida termina en rollback y el servicio comprueba titularidad y relee el par en una nueva transacción de lectura. El resultado es `200` para una interna existente, `409` si la fila confirmada es externa o un error si no puede reconciliarse. La prueba de concurrencia fuerza que dos peticiones vean primero el par libre y comprueba que la recuperación tiene un recurso transaccional distinto del que se revirtió.

## 5. Integración Angular

La entrada del módulo presenta la bandeja paginada si la sesión anuncia `VIEW_OWN_INTERNAL_REQUESTS`, incluso si el registro está deshabilitado. El diálogo consulta el seguimiento de la participación seleccionada mediante `GET` filtrado. Presenta el estado, el número y, para un histórico, el identificador del certificado cuando existe. En el mock habitual indica que aún no se reciben solicitudes nuevas.

En el entorno aislado, con permiso de alta y sin solicitud interna previa, el diálogo permite confirmar o cancelar. Durante el envío desactiva la acción, obtiene el CSRF mediante el cliente del host y espera el resultado antes de mostrar éxito. El reintento envía la misma participación; un `200` indica que la solicitud ya estaba registrada. Un éxito actualiza la bandeja abierta y no recarga el portafolio ni cambia sus filtros. El cliente cancela la espera si cambia la revisión de sesión, incluso durante la obtención de CSRF; cancelar la espera del navegador no revierte una transacción ya confirmada. Un `403` del registro no elimina el acceso al portafolio.

## 6. Pruebas y validación

### Pruebas automatizadas locales

| Nivel | Cobertura |
|---|---|
| Spring Boot, MockMvc y H2 | Escritura real en memoria, reintento de respuesta perdida, dos participaciones y dos docentes, mismo `404`, conflicto externo sin datos del caso, histórico emitido intacto, rollback ante fallo antes del commit, UNIQUE concurrente y recuperación en una transacción nueva, otra clave única no recuperable, cuerpo inválido, CSRF, ausencia de sesión, permiso insuficiente y revocación de `DOCENTE`. Se comprobaron los conteos de casos, revisiones y certificados y se consultó la fila creada por el `GET` de 4A. |
| Configuración y regresión | Sin servicio, repositorio de comandos ni mapping `POST` en mock normal o WSO2; una cabecera de prueba no activa el alta y el perfil combinado no pasa la guarda del host. Suites de identidad, portafolio y seguimiento de 4A. |
| Angular en Brave Headless | Lectura de solicitudes con permiso independiente, ausencia de opción de registro en modo de lectura, confirmar/cancelar, doble clic, estado de envío, histórico, reintento, `401/403/404/409/503`, cambio de sesión durante CSRF o POST y conservación del portafolio. |

Comando de backend: `bash ./gradlew --offline --no-daemon --rerun-tasks --console=plain test bootJar`. La validación de Angular usa `ng test --watch=false --browsers=ChromeHeadless`, con Brave en `CHROME_BIN`, y las compilaciones `local` y `wso2`.

**Backend:** 124 pruebas aprobadas, sin fallos ni omisiones; `bootJar` generado. No se ejecutaron las tareas optativas que conectan a Oracle. **Frontend:** 61 pruebas aprobadas; ambas configuraciones compilaron. Se mantiene la advertencia preexistente de `fast-sha256` en la compilación.

**Recorrido integrado automatizado:** Brave, Angular y su proxy, Spring Boot y H2 en memoria. La participación `44` devolvió `409` y se mostró el conflicto. En la `42` se canceló una primera confirmación, se registró con `201` y la bandeja abierta se actualizó. Al repetir el mismo `POST` se obtuvo `200`; al recargar, el detalle mostró la misma solicitud `1000` como `REGISTRADA`, sin certificado.

### Validación manual del usuario

El usuario confirmó que el sandbox inició correctamente y que Carlos Andrade ingresó al portafolio sintético. Verificó los siguientes escenarios:

| Escenario | Resultado observado |
|---|---|
| Registrar una solicitud para la participación `42` | Se creó en estado `REGISTRADA` y siguió visible al recargar. |
| Repetir el registro para la participación `42` | Se recuperó la solicitud existente sin duplicarla. |
| Intentar el registro para la participación `44` | Se mostró el conflicto por una solicitud existente de otra vía. |
| Intentar registrar como Paula Analista | No pudo registrar solicitudes. |

Las escrituras de esta validación se realizaron en H2. No se utilizó el Oracle histórico `TESIS_ESPE` para escribir.

## 7. Evidencia de aislamiento de Oracle

No se abrió una conexión Oracle para esta fase y no se tocaron tablas, datos, cuentas, permisos ni migraciones de `database/`. `OracleDataSourceGuard`, `AuthModeGuard` y las propiedades normales del datasource no cambiaron: mock sigue exigiendo `TESIS_APP_RO`, Hikari conserva `read-only=true`, Hibernate conserva `ddl-auto=none`, Flyway está deshabilitado y SQL init sigue en `never`. La inspección de `bootJar` confirmó que el JAR no contiene la configuración de prueba, el adaptador H2, el fixture ni el motor H2. El mismo nombre de esquema en H2 permite comprobar las consultas calificadas sin depender de Oracle.

## 8. Limitaciones para una futura escritura real

La prueba valida la atomicidad y el diagnóstico del índice en H2, no los bloqueos, permisos ni traducción de errores de Oracle. Para un destino autorizado hará falta otra configuración explícita, un repositorio de comandos ligado exclusivamente a un pool de escritura aprobado y un gestor dedicado. El adaptador deberá identificar `UQ_SOL_PERSONA_PART` con el diagnóstico físico de Oracle, incluso si se informa al confirmar. `TESIS_APP_RO` seguirá siendo lector. La recepción real de solicitudes, la elegibilidad, la emisión y la firma institucional conservan sus aprobaciones pendientes en el [plan](plan_fase_4.md).

## 9. Resumen de Git

Rama `feat/registro-interno-simulado`. La base incluye `406fa73` (seguimiento de 4A). Se añadieron el contrato y el servicio de comandos en `backend/src/main/java/.../core/`, la integración de seguridad en `config/MockSecurityConfig.java` y `security/MockAuthFilter.java`, y el entorno H2, fixture y pruebas en `backend/src/test/`. `backend/build.gradle` ofrece la tarea de demostración. Angular incorpora el cliente, el diálogo y la bandeja en `frontend/src/app/modules/certificados/`, reutiliza CSRF del host y añade `frontend/proxy.sandbox.conf.json`. La documentación actualizada está en `docs/tesis/cierre_fase_4b.md` y `docs/tesis/estado_actual.md`. La fase deja 16 archivos rastreados modificados y 19 nuevos sin rastrear. Se conservaron los cambios preexistentes, sin credenciales, staging ni commits.

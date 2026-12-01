# Cierre técnico — Fase 3A: consultas de investigación propias

**Estado:** Fase 3A validada. El equipo repitió las pruebas manuales de integración con Oracle XE 21c después de la corrección del `403`; los cinco escenarios ejecutados dieron el resultado esperado. Por separado, la suite automatizada local aprobó 75 pruebas. Oracle 19c no se validó. La referencia de diseño es el [plan aprobado](plan_fase_3a.md).

## 1. Endpoints y permisos

| Endpoint `GET` | Resultado |
|---|---|
| `/api/v1.0/private/me/participations` | Portafolio paginado: proyectos directos, libros, publicaciones, grupos y redes. |
| `/api/v1.0/private/me/participations/{participationId}` | Detalle de una participación propia, con las funciones, la ficha de categoría y los proyectos vinculados cuando corresponda. |

El listado admite `category` (`PROYECTO`, `LIBRO`, `PUBLICACION`, `GRUPO`, `RED`), `participationStatus` (`REGISTRADA`, `COMPLETADA`, `ABANDONADA`, `ANULADA`), `page` desde `0`, `size` de `1` a `100` y `sort=campo,dirección`. Los campos de orden son `startDate`, `name` y `participationId`; las direcciones son `asc` y `desc`. Por omisión se usan `page=0`, `size=20` y `sort=startDate,desc`. Las fechas nulas quedan al final y se desempata por `ID_PARTICIPACION ASC` cuando el campo principal no es el identificador. Se rechazan parámetros desconocidos, repetidos o inválidos con `400`, incluidos los de identidad. El detalle solo admite su ID de ruta, entero positivo del rango de `NUMBER(10,0)`.

El permiso de aplicación `VIEW_OWN_PARTICIPATIONS` se concede exclusivamente cuando el actor resuelto desde la sesión tiene el rol Oracle `DOCENTE`, incluso si tiene otros roles. Es una política **provisional del prototipo**. El filtro HTTP exige la autoridad; el servicio vuelve a comprobarla y obtiene el `personId` del contexto del servidor; el repositorio enlaza ese ID como condición obligatoria en todas las consultas. No se modificaron el inicio de sesión, la rotación, CSRF ni el cierre de sesión. Los roles siguen separados de las autoridades; `/private/me` conserva su estructura y anuncia el permiso efectivo.

| Situación | HTTP |
|---|---|
| Consulta correcta, sin resultados o con página fuera de rango | `200`. La página vacía conserva el total filtrado. |
| Parámetros o ID de ruta inválidos | `400` |
| Sesión ausente o inválida | `401` |
| Sesión válida sin `DOCENTE` | `403` |
| Participación ajena o inexistente para un docente | `404` con el mismo cuerpo en ambos casos |
| Fallo de disponibilidad de Oracle | `503` sin SQL ni datos de terceros |

Las rutas solo se registran en `mock`; este perfil sigue exigiendo modo local y escucha en loopback. El perfil `wso2` no registra las rutas ni el controlador.

## 2. DTO y consultas

- `ParticipationPageResponseDTO`: `items`, `page`, `size`, `totalElements`, `totalPages`.
- `ParticipationSummaryResponseDTO`: ID de participación, categoría, nombre, estado, período, estado del proyecto directo y nombres de funciones.
- `ParticipationDetailResponseDTO`: identificación, categoría, nombre, estado, período, observación, funciones con descripción, proyecto directo o actividad, y proyectos relacionados. La actividad incluye la descripción y la ficha de libro, publicación, grupo o red.

Los estados salen de las columnas originales. Los parámetros y las colecciones se mantienen separados de los datos de identidad. Una ficha de categoría ausente se representa como `categoryDetails: null`; una ficha presente conserva el objeto y sus campos opcionales nulos. Las colecciones vacías son `[]`. Oracle `DATE` se proyecta como fecha-hora local sin zona y conserva los segundos; `SJR` usa `BigDecimal` y `H_INDEX` usa `Long`. No se infiere elegibilidad.

Las [consultas implementadas](../../backend/src/main/java/ec/edu/espe/sigi/certificates/core/repository/research/ParticipationReadQueriesImpl.java) son proyecciones SQL nativas de Spring Data JPA/Hibernate, enlazadas por titular y con el esquema explícito `TESIS_ESPE`:

| Consulta | Estrategia |
|---|---|
| Página | Filtra antes de `OFFSET … FETCH`; une solo el proyecto directo y la actividad, con una fila por `ID_PARTICIPACION`. No incluye el `CLOB` ni colecciones. |
| Conteo | Comparte los predicados de titular, categoría y estado con la página; cuenta participaciones, no filas de funciones o proyectos. |
| Funciones | Una consulta por lote para los IDs visibles o para un ID en el detalle; mantiene las funciones como valores individuales. |
| Cabecera de detalle | Aplica titular e ID en la misma consulta. Une las fichas de subtipo por `ID_ACTIVIDAD` y categoría, conservando actividades sin ficha. |
| Proyectos vinculados | Parte de la participación propia y recorre `ACTIVIDAD_PROYECTO`; devuelve el estado de cada proyecto y la observación del vínculo. |

El listado usa como máximo tres consultas de investigación; el detalle usa como máximo tres y no busca colecciones tras un `404`. La revalidación de identidad se ejecuta aparte. Las nueve entidades nuevas siguen el [DDL Oracle V2](../../database/referencia/esquema_oracle_v2.sql), incluidas las dos claves compuestas. El escaneo registra tres entidades de identidad y nueve de investigación, con el CRUD de `CERTIFICADOS` excluido. Continúan `TESIS_APP_RO`, Flyway deshabilitado, `ddl-auto=none` y SQL init `never`.

**Verificación del código:** la página, el conteo, el detalle, las funciones y los proyectos relacionados filtran por `PARTICIPACION.ID_PERSONA`, enlazado al titular de la sesión del servidor. Las cinco categorías usan tablas del modelo V2: `PROYECTO_INVESTIGACION` para proyectos directos y `ACTIVIDAD_CERTIFICABLE` con `LIBRO`, `PUBLICACION`, `GRUPO_INVESTIGACION` o `RED_INVESTIGACION` para las demás. El flujo de portafolio solo ejecuta consultas `SELECT`.

## 3. Pruebas automatizadas locales

Desde `backend/`:

```bash
bash ./gradlew --offline --no-daemon --rerun-tasks test
```

**Resultado: 75 pruebas aprobadas.** A las 73 pruebas locales previas con H2 y mocks se añadieron dos regresiones para el caso del analista: una con MockMvc y otra con HTTP real contra Tomcat embebido, con identidad y repositorio simulados. Esta suite no se conectó a Oracle ni ejecutó sus tareas optativas.

| Grupo | Cobertura verificada |
|---|---|
| MockMvc y cadena de seguridad | Docente con varios roles, otros roles sin permiso, revocación al cambiar el rol, sesión ausente, propietario frente a ajeno e inexistente, parámetros repetidos o inválidos, estado `503` y contrato JSON con nulos. |
| Regresión del `403` | La misma sesión de `analista-paula` obtiene `200` en `/private/me` con solo `VIEW_OWN_CONTEXT` y `403` sin cuerpo al pedir el portafolio. MockMvc comprueba que no se dispara `sendError`; la prueba HTTP confirma el estado final que entrega Tomcat. |
| JPA/Hibernate con H2 en memoria | Las cinco categorías, funciones múltiples, actividad con y sin proyectos, reingresos, precisión temporal, ficha ausente frente a ficha con nulos, orden y conteo filtrado, páginas estables, aislamiento por titular y número de consultas. H2 se usa solo en pruebas, en modo Oracle y con datos sintéticos definidos en un CTE de solo lectura. El adaptador de pruebas sustituye el calificador de esquema; no crea tablas ni carga filas mediante DML. |
| Configuración de los perfiles | Metamodelo exacto de 12 entidades, dos nuevas PK compuestas, rutas presentes solo en mock, exclusión del CRUD de plantilla e inicializadores deshabilitados. Se comprobó el arranque con un datasource simulado, sin conexión Oracle. |

## 4. Prueba manual contra Oracle XE 21c

El equipo confirmó en el navegador los siguientes resultados después de aplicar la corrección. La prueba integró Angular, Spring Boot y Oracle XE 21c con el esquema `TESIS_ESPE` y la cuenta de lectura `TESIS_APP_RO`.

| Escenario manual | Resultado observado |
|---|---|
| Docente consulta el listado de participaciones propias | `200` |
| Docente consulta el detalle de una participación propia | `200` |
| Docente intenta consultar una participación ajena | `404` |
| Paula Analista consulta su contexto y luego el portafolio con la misma sesión | `/private/me` → `200`; portafolio → `403` |
| Petición al portafolio sin sesión | `401` |

La comprobación de las cinco categorías por separado, el `404` indistinguible para un ID inexistente, el `503` ante un fallo simulado y la ausencia de rutas en WSO2 corresponden a las pruebas automatizadas de la sección 3. La revisión del código confirma que el portafolio solo usa `SELECT`; el ensayo manual no fue una auditoría de las operaciones de base de datos.

### Causa y corrección del estado HTTP

Las trazas locales confirmaron que la petición original mantenía el principal autenticado. Spring Security rechazaba el permiso correctamente, pero `AccessDeniedHandlerImpl` llamaba a `sendError(403)`. Tomcat volvía a despachar a `/error`; ese despacho entraba como anónimo y el `AuthenticationEntryPoint` reemplazaba el estado por `401`. El controlador, el servicio y el manejador global de excepciones no intervenían en ese rechazo.

`MockSecurityConfig` ahora fija `403` directamente, sin cuerpo ni despacho de error, al denegar los dos `GET` del portafolio. Se conserva el `AuthenticationEntryPoint` para el `401`, el manejador anterior para otras rutas y los permisos y filtros de titularidad existentes. La repetición manual con Paula confirmó el cambio de `401` a `403` en el portafolio manteniendo el `200` en `/private/me`.

### Procedimiento para repetir el ensayo, previa autorización

1. Confirmar con quien administra Oracle el servicio `xepdb1`, la PDB `XEPDB1` y la lectura de las tablas de identidad e investigación mediante `TESIS_APP_RO`. Usar datos existentes y alias ficticios aprobados; elegir un docente con participaciones, otro docente para verificar aislamiento y una persona sin `DOCENTE`.
2. Suministrar `TESIS_ORACLE_JDBC_URL`, `TESIS_ORACLE_USERNAME=TESIS_APP_RO` y `TESIS_ORACLE_PASSWORD` mediante el mecanismo autorizado. La URL Thin debe apuntar al servicio y no contener credenciales. Configurar los alias en un archivo externo con `app.auth.mock.aliases.<alias-aprobado>=<id-persona-aprobado>`.
3. Desde `backend/`, iniciar el perfil local con el catálogo externo:

   ```bash
   APP_ENV=local SPRING_PROFILES_ACTIVE=mock \
     SPRING_CONFIG_ADDITIONAL_LOCATION=file:/ruta/catalogo-local.properties \
     bash ./gradlew bootRun
   ```

4. En otra terminal, usar el mismo host de loopback durante todo el flujo. El siguiente ejemplo requiere `curl` y `jq`; `docente-carlos` debe estar aprobado y configurado en el catálogo externo. Ejecutarlo en un subshell protege el archivo temporal de cookies y lo elimina al salir:

   ```bash
   (
     set -euo pipefail
     umask 077
     cookies=$(mktemp)
     trap 'rm -f "$cookies"' EXIT
     api=http://127.0.0.1:8080/api/v1.0
     portfolio="$api/private/me/participations"
     curl -sS -o /dev/null -w 'Sin sesión: %{http_code}\n' "$portfolio"
     csrf=$(curl -fsS -b "$cookies" -c "$cookies" "$api/dev/mock/csrf" | jq -er '.token')
     curl -fsS -b "$cookies" -c "$cookies" -H "X-XSRF-TOKEN: $csrf" \
       -H 'Content-Type: application/json' --data '{"alias":"docente-carlos"}' \
       "$api/dev/mock/session"
     csrf=$(curl -fsS -b "$cookies" -c "$cookies" "$api/dev/mock/csrf" | jq -er '.token')
     curl -fsS -b "$cookies" "$api/private/me" | jq '.roles, .permissions'
     curl -fsS -b "$cookies" "$portfolio?page=0&size=2&sort=startDate,desc" \
       | jq '{totalElements, totalPages, ids: [.items[].participationId]}'
     curl -fsS -b "$cookies" "$portfolio?category=PUBLICACION&participationStatus=COMPLETADA" \
       | jq '{totalElements, totalPages}'
     id=$(curl -fsS -b "$cookies" "$portfolio?size=1" | jq -r '.items[0].participationId // empty')
     if [ -n "$id" ]; then
       curl -fsS -b "$cookies" "$portfolio/$id" \
         | jq '{participationId, category, functions: (.functions | length), projects: (.relatedProjects | length)}'
     fi
     curl -fsS -b "$cookies" -c "$cookies" -X DELETE -H "X-XSRF-TOKEN: $csrf" "$api/dev/mock/session"
     curl -sS -o /dev/null -w 'Tras cerrar sesión: %{http_code}\n' -b "$cookies" "$portfolio"
   )
   ```

5. Para repetir el caso corregido, reiniciar Spring Boot con el cambio, iniciar sesión en Angular como `analista-paula` y usar el mismo origen y la misma sesión para ambos `GET`. En la pestaña Red del navegador, confirmar `/api/v1.0/private/me` → `200` con solo `VIEW_OWN_CONTEXT` y `/api/v1.0/private/me/participations?page=0&size=5` → `403` con cuerpo vacío. Esperar `401` sin sesión, `200` para la lista y el detalle propio del docente y el mismo `404` para un ID ajeno o inexistente. Comparar varias páginas y el total filtrado con los `SELECT` del [plan](plan_fase_3a.md#7-consultas-sql-de-referencia), sin publicar identificadores ni valores de sesión en evidencias compartidas.

## 5. Archivos y resumen de Git

Rutas Java relativas a `backend/src/main/java/ec/edu/espe/sigi/certificates/`, salvo indicación contraria.

| Estado | Archivos |
|---|---|
| Modificados, configuración y seguridad | `config/IdentityPersistenceConfig.java`, `config/MockSecurityConfig.java`, `core/model/identity/IdentityPermission.java`, `security/MockAuthFilter.java`, `utils/ApiConstants.java`. |
| Nuevos, modelo de investigación | `core/model/research/`: `Participation.java`, `ResearchProject.java`, `ResearchActivity.java`, `ParticipationFunction.java`, `ParticipationFunctionId.java`, `ActivityProject.java`, `ActivityProjectId.java`, `Book.java`, `Publication.java`, `ResearchGroup.java`, `ResearchNetwork.java`, `ParticipationCategory.java`, `ParticipationStatus.java`, `ParticipationSearch.java`. |
| Nuevos, consulta y seguridad | `core/repository/research/`: `ParticipationQueryRepository.java`, `ParticipationReadQueries.java`, `ParticipationReadQueriesImpl.java`, `ParticipationRows.java`; `core/mapper/research/ParticipationRowMapper.java`; `core/service/research/ParticipationQueryService.java`; `security/ParticipationAccess.java`. |
| Nuevos, HTTP y DTO | `core/controller/research/`: `ParticipationController.java`, `ParticipationRequestParameters.java`; `core/dto/research/`: `ParticipationPageResponseDTO.java`, `ParticipationSummaryResponseDTO.java`, `ParticipationDetailResponseDTO.java`. |
| Build y pruebas | Modificados: `backend/build.gradle`, `backend/src/test/java/.../OracleConfigurationTest.java` y `backend/src/test/java/.../security/MockSessionSecurityTest.java`. Nuevos: `backend/src/test/java/.../core/repository/research/ParticipationQueryRepositoryTest.java` y `backend/src/test/resources/research/participation-fixture.sql`. |
| Documentación | Actualizado `docs/tesis/estado_actual.md`; nuevo este informe; el plan local se trasladó de la raíz a `docs/tesis/plan_fase_3a.md`, con sus enlaces corregidos y la decisión de autorización aprobada. |

Resumen de la fase: **9 archivos rastreados modificados** y **30 nuevos sin rastrear**, incluido el plan en su ubicación definitiva. No hay cambios preparados para commit. El resumen excluye cambios preexistentes de otras fases. No se añadieron credenciales ni se hicieron commits. El frontend, el DDL y las migraciones no se modificaron.

## 6. Riesgos pendientes

- La prueba manual con XE 21c cubrió los escenarios HTTP enumerados; no se registraron comprobaciones específicas de la extracción de `DATE` y `CLOB`, los permisos efectivos de la cuenta ni el plan de ejecución. La ejecución con Oracle 19c sigue sin verificarse.
- La paginación por desplazamiento es estable para datos sin cambios. Si otra aplicación actualiza el esquema entre la página, el conteo o las lecturas de detalle, `READ COMMITTED` no garantiza una instantánea común. Las páginas profundas pueden resultar costosas.
- La descripción completa del `CLOB` se materializa solo en el detalle. Falta comprobar el tamaño real de las descripciones y el coste de ese acceso con datos autorizados.
- El alcance termina en la consulta. La política definitiva de autorización y la elegibilidad institucional siguen pendientes.

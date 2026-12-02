# Cierre técnico — Fase 4A: consulta de solicitudes internas

**Estado:** Fase 4A implementada y validada manualmente en el piloto local con Angular, Spring Boot y Oracle XE 21c, usando `TESIS_APP_RO`. El alcance es exclusivamente de lectura: el docente consulta solicitudes internas existentes y los metadatos de sus certificados asociados. La implementación sigue el [plan de la fase 4](plan_fase_4.md).

## 1. Arquitectura de lectura

`InternalRequestQueryController` valida la petición y delega en `InternalRequestQueryService`. El servicio exige la capacidad correspondiente, obtiene el titular de la sesión y utiliza transacciones `@Transactional(readOnly = true)`. `InternalRequestQueryRepository` ejecuta proyecciones SQL nativas con Hibernate; `InternalRequestMapper` convierte la proyección a DTO con MapStruct.

Las proyecciones permiten leer `TESIS_ESPE.SOLICITUD_CERTIFICADO` y `TESIS_ESPE.CERTIFICADO` sin registrar entidades adicionales ni relaciones de escritura. `IdentityPersistenceConfig` conserva las 12 entidades de identidad e investigación y el CRUD de ejemplo `CERTIFICADOS.CERTIFICATE` sigue excluido. La configuración existente conserva `TESIS_APP_RO`, Hikari en solo lectura, `ddl-auto=none`, Flyway deshabilitado y `spring.sql.init.mode=never`.

## 2. Endpoints y parámetros

| Método y ruta | Contrato |
|---|---|
| `GET /api/v1.0/private/me/certificate-requests` | Página de solicitudes internas propias. Admite `page` desde `0` (por defecto `0`), `size` de `1` a `100` (por defecto `20`) y `participationId` opcional. Orden fijo por `FECHA_SOLICITUD DESC, ID_SOLICITUD DESC`. |
| `GET /api/v1.0/private/me/certificate-requests/{requestId}` | Detalle de una solicitud interna propia. No admite parámetros de consulta. |

Los identificadores HTTP son enteros positivos de hasta `9 999 999 999`. Los parámetros desconocidos, repetidos o inválidos se rechazan con `400`. Una lista sin coincidencias devuelve `200` con `items: []`, `totalElements: 0` y `totalPages: 0`; una página fuera de rango conserva los totales del conjunto filtrado. Las respuestas privadas usan `Cache-Control: no-store`.

## 3. DTO y SQL

- `InternalRequestResponseDTO`: `requestId`, `participationId`, `status`, `requestedAt`, `certificate`. El objeto `certificate` es `null` cuando no hay fila asociada; cuando la hay expone solo `certificateId`, `identifier` e `issuedAt`.
- `InternalRequestPageResponseDTO`: `items`, `page`, `size`, `totalElements`, `totalPages`.
- El estado se devuelve tal como está registrado, incluidos los siete literales del `CHECK` V2. Si `EMITIDA` y la presencia del certificado no coinciden, se conservan ambos hechos y se registra un aviso técnico con el ID de solicitud. La API no altera el histórico ni infiere elegibilidad.
- Oracle V2 define ambas fechas como `TIMESTAMP(6)` sin zona. El mapper las interpreta como hora de negocio de `America/Guayaquil`, la zona ya configurada en Spring, y devuelve ISO 8601 con offset explícito (por ejemplo, `2025-02-11T10:00:00.123456-05:00`).

El SQL de la página, ilustrado con el filtro opcional presente, es:

```sql
SELECT s.id_solicitud AS request_id, s.id_participacion AS participation_id,
       s.estado AS request_status, s.fecha_solicitud AS requested_at,
       c.id_certificado AS certificate_id, c.identificador AS certificate_identifier,
       c.fecha_emision AS issued_at
FROM TESIS_ESPE.SOLICITUD_CERTIFICADO s
LEFT JOIN TESIS_ESPE.CERTIFICADO c ON c.id_solicitud = s.id_solicitud
WHERE s.id_persona = :ownerId AND s.id_caso IS NULL
  AND s.id_participacion = :participationId
ORDER BY s.fecha_solicitud DESC, s.id_solicitud DESC
OFFSET :rowOffset ROWS FETCH NEXT :pageSize ROWS ONLY
```

El conteo usa `COUNT(*)` en `SOLICITUD_CERTIFICADO` con el mismo titular, vía y filtro, sin join. El detalle usa la misma proyección y el predicado `s.id_solicitud = :requestId`, sin paginación ni filtro por participación. `UQ_CERT_SOLICITUD` en el DDL V2 permite como máximo un certificado por solicitud, y `UQ_SOL_PERSONA_PART` como máximo una solicitud para el par titular–participación. El filtro afecta tanto los resultados como los totales. El `LEFT JOIN` conserva solicitudes sin certificado; el SQL no accede a expedientes, revisiones ni firmantes, ni extrae imágenes, BLOB o PDF.

## 4. Seguridad y titularidad

Spring restaura la sesión local y vuelve a consultar la persona y sus roles en cada petición. En este piloto, `DOCENTE` concede provisionalmente `VIEW_OWN_INTERNAL_REQUESTS`, que `/private/me` anuncia separado de `VIEW_OWN_PARTICIPATIONS`. Los roles `ANALISTA` o `DIRECTOR_INVESTIGACION`, sin `DOCENTE`, no conceden esta capacidad. `OwnResourceAccess` comprueba la autoridad específica del servicio y obtiene el ID del `MockPrincipal`; el cliente no proporciona el titular.

| Situación | Respuesta |
|---|---|
| Sin sesión válida | `401`. |
| Sesión válida sin capacidad | `403`; Spring Security fija el estado directamente para evitar que el despacho a `/error` lo sustituya por `401`. |
| Solicitud ajena, externa (incluso del propio titular) o inexistente | Mismo `404` y mismo cuerpo: «Solicitud no encontrada». |
| Datos no disponibles | `503` sin revelar SQL. Si falla la restauración de la identidad, la respuesta se genera en el filtro antes del controlador. |

Los dos mappings están restringidos al perfil `mock` local. En `wso2` no se registra el controlador. El filtro conserva la denegación por defecto; no se concede un permiso de creación ni se publica `POST`.

## 5. Pruebas automatizadas locales

**Resultado: 99 pruebas de backend aprobadas, sin fallos ni omisiones.** La suite usó H2 y mocks; no se conectó a Oracle. La validación manual contra Oracle se documenta por separado.

Comando desde `backend/`, sin red hacia Oracle:

```bash
bash ./gradlew --offline --no-daemon --rerun-tasks --console=plain test
```

| Nivel | Cobertura |
|---|---|
| H2 en modo Oracle y Hibernate | Dos docentes con datos y un tercero sin solicitudes; múltiples históricos y los siete estados V2; certificado y nulos; fechas con microsegundos; filtro por participación; orden y desempate entre páginas; mismos predicados en página y conteo; aislamiento de externos y terceros; rechazo de la autoridad del portafolio por sí sola. El fixture es un CTE de solo lectura, sin crear tablas ni escribir filas. |
| MockMvc y Tomcat embebido | Contratos JSON con y sin certificado, página vacía, parámetros inválidos, mismos `404`, `401` sin sesión, `403` sin permiso y tras retirar `DOCENTE`, fallos simulados de disponibilidad (`503`), rechazo de `POST` con CSRF válido y `403` comprobado por HTTP real en ambos `GET` y en el portafolio. |
| Configuración y regresión | Mappings exclusivos de `mock`, ausencia en `wso2`, metamodelo sin entidades de plantilla, inicializadores desactivados y suites previas de autenticación, identidad y consultas del portafolio. |

## 6. Validación manual con Oracle XE 21c

El usuario confirmó la validación de la integración Angular, Spring Boot y Oracle XE 21c con la cuenta `TESIS_APP_RO`. Con la identidad ficticia **Carlos Andrade Demo**, se reportaron estos resultados (rutas relativas a `/api/v1.0`):

| Consulta | Resultado observado |
|---|---|
| `GET /private/me` | `200`. Permisos: `VIEW_OWN_CONTEXT`, `VIEW_OWN_PARTICIPATIONS` y `VIEW_OWN_INTERNAL_REQUESTS`. |
| `GET /private/me/certificate-requests` | `200`. Una solicitud interna y una página. Solicitud `1`, participación `8`, estado `EMITIDA`, certificado asociado `DEMO-INT-1`. |
| `GET /private/me/certificate-requests/1` | `200`. La fecha de solicitud se devolvió con offset `-05:00`. |

Las demás comprobaciones manuales de acceso realizadas devolvieron los resultados esperados; no se reportó un desglose adicional por escenario. La solicitud y el certificado consultados ya existían. La validación no creó solicitudes, no emitió certificados y no incluyó descarga de PDF.

### Procedimiento para repetir la validación

**Solo previa autorización explícita.** La validación de esta fase consiste en consultas y no requiere cuentas o permisos de escritura.

1. Confirmar el destino Oracle XE 21c (`XEPDB1` en el entorno documentado), el usuario de sesión `TESIS_APP_RO` y los permisos efectivos de consulta. Se pueden verificar ambas tablas sin recuperar filas: `SELECT ID_SOLICITUD FROM TESIS_ESPE.SOLICITUD_CERTIFICADO WHERE 1 = 0` y `SELECT ID_SOLICITUD FROM TESIS_ESPE.CERTIFICADO WHERE 1 = 0`. No usar el propietario como cuenta de aplicación.
2. Iniciar Spring Boot en `mock` local con los secretos fuera del repositorio y el catálogo de alias aprobado. Para configurar el servicio y obtener una sesión por HTTP, reutilizar el [procedimiento de 3A](cierre_fase_3a.md#procedimiento-para-repetir-el-ensayo-previa-autorización): token CSRF, login y cookie de sesión. Comprobar que `/private/me` anuncia `VIEW_OWN_INTERNAL_REQUESTS` para el docente. Los `GET` no requieren cabecera CSRF.
3. Con esa cookie, pedir `/api/v1.0/private/me/certificate-requests?page=0&size=2`, la siguiente página, el filtro `?participationId=<id-aprobado>` y el detalle `/{requestId}` bajo la misma ruta. Comparar orden, conteo, estado, metadatos y zona con las consultas de la sección 3 mediante IDs aprobados. Usar solo históricos de prueba existentes y registrar como pendiente todo escenario para el que no haya datos, sin crearlos.
4. Comprobar `200` con total cero para una coincidencia vacía, `404` idéntico para ID ajeno, externo e inexistente, `403` con un actor sin capacidad y `401` al omitir la cookie. Repetir un `GET` del portafolio con el docente. No provocar una caída de Oracle para comprobar `503`; ese fallo está cubierto localmente por simulación.

## 7. Riesgos y limitaciones

- La validación manual se realizó en **Oracle XE 21c** con los datos existentes del piloto. Oracle 19c no se probó y no se reportaron mediciones de rendimiento.
- El orden es determinista para datos estables. Con `READ COMMITTED`, dos consultas de una misma página (filas y conteo), o páginas sucesivas, pueden observar cambios confirmados por otra aplicación. Las páginas muy profundas pueden ser más costosas.
- La zona no está guardada en las columnas V2. Si un histórico fue escrito con otra hora local, el offset de la API no permite recuperar el huso original.

## 8. Resumen de Git

Rama `feat/portafolio-investigacion`. En `backend/src/main/java/ec/edu/espe/sigi/certificates/` se añadieron las capas `core/*/requests`, se compartió la validación entre controladores y `ParticipationAccess` pasó a `OwnResourceAccess` con una autoridad explícita para cada caso de uso. Cambios de integración en `MockSecurityConfig`, `MockAuthFilter`, `IdentityPermission` y `ApiConstants`.

En `backend/src/test/` se incorporaron `InternalRequestQueryRepositoryTest` y su fixture, y se actualizaron `OracleConfigurationTest`, `MockSessionSecurityTest` y `ParticipationQueryRepositoryTest`. En `docs/tesis/` se añadieron este cierre y la entrada de avance en `estado_actual.md`. No se modificaron Angular, el esquema ni las configuraciones de conexión. Se conservaron los cambios preexistentes del repositorio; no se añadieron credenciales ni se realizó ningún commit.

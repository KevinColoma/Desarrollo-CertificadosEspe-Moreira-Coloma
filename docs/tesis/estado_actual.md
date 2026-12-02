
# Estado actual — Sistema de Certificados ESPE

## Base de datos vigente

- Esquema y propietario: `TESIS_ESPE`
- Servicio Oracle: `xepdb1`; PDB: `XEPDB1` (verificados en DBeaver).
- Motor de desarrollo: Oracle XE 21c
- Compatibilidad prevista: Oracle 19c
- Modelo vigente: [V2, 17 tablas](modelo_v2.dbml)
- Gestión mediante Docker, Portainer y DBeaver

La base ya fue creada y poblada. No debe recrearse
ni modificarse automáticamente.

## Avance del backend — Fase 1 validada

- Configuración común del datasource mediante variables de entorno, sin valores de conexión por defecto.
- Flyway e inicialización SQL deshabilitados. El CRUD del esquema de ejemplo queda inactivo.
- Las exclusiones de `HibernateJpaAutoConfiguration` y `JpaRepositoriesAutoConfiguration` fueron temporales, solo para la fase 1.
- Verificación local repetida para el cierre: `bash ./gradlew --offline --no-daemon --rerun-tasks test`, cuatro pruebas aprobadas, incluida la comprobación de `mock` y `wso2` con un datasource simulado. Esta ejecución no se conectó a Oracle.
- **Prueba JDBC real aprobada:** `bash ./gradlew oracleReadOnlyTest` terminó con `BUILD SUCCESSFUL` en Oracle XE 21c en Docker, con la cuenta de lectura `TESIS_APP_RO`, el servicio `xepdb1` y la PDB `XEPDB1`. Se verificaron la visibilidad de las 17 tablas de `TESIS_ESPE` y el permiso de consulta sobre `PERSONA` sin recuperar filas.
- Instrucciones de verificación en el [README del backend](../../backend/README.md).
- Evidencia y condiciones de cierre en el [informe de la fase 1](../../cierre_fase_1.md).

## Avance del backend — Fase 2A validada

- JPA reactivado solo para las entidades y repositorios de `TESIS_ESPE.PERSONA`, `ROL` y `PERSONA_ROL`. La entidad y el repositorio `CERTIFICADOS` de la plantilla siguen fuera de JPA.
- Servicio interno de consulta de personas y sus roles registrados, con DTO y transacción de solo lectura. No se añadieron endpoints ni se conectó el servicio al login.
- Se mantienen `spring.jpa.hibernate.ddl-auto=none`, `spring.flyway.enabled=false` y `spring.sql.init.mode=never`, sin modificaciones automáticas en Oracle.
- Compilación y suite local sin Oracle: 11 pruebas aprobadas. Los perfiles `mock` y `wso2` inicializaron los tres repositorios JPA con un datasource simulado, sin cargar el modelo de la plantilla.
- **Prueba JPA real aprobada:** `bash ./gradlew oracleIdentityReadOnlyTest --rerun-tasks --console=plain` terminó con `BUILD SUCCESSFUL in 16s`. La cuenta de lectura `TESIS_APP_RO` verificó en Oracle XE 21c (servicio `xepdb1`, PDB `XEPDB1`) la consulta JPA de una persona, su rol y la relación de clave compuesta en `TESIS_ESPE`.
- Detalles en el [informe de la fase 2A](cierre_fase_2a.md).

## Avance del backend — Fase 2B validada

- Autenticación simulada local mediante sesión HTTP y catálogo cerrado de alias. El catálogo versionado permanece vacío; los alias autorizados se configuran externamente. Se eliminaron la identidad predeterminada y las cabeceras como fuente de autenticación.
- El contexto propio consulta los roles vigentes en Oracle mediante el servicio de identidad. Al cierre de la fase 2B, el único permiso activo era `VIEW_OWN_CONTEXT`; todavía no había permisos de negocio ni registro externo habilitados.
- Las mutaciones de sesión requieren CSRF. El perfil `mock` exige configuración local explícita y escucha en loopback.
- Validación local: 39 pruebas aprobadas con servicios simulados. Angular no se modificó.
- **Validación funcional contra Oracle XE 21c aprobada:** acceso sin sesión `401`, obtención del token CSRF e inicio con `docente-carlos` (`204`). `/api/v1.0/private/me` devolvió a Carlos Andrade Demo con los roles `DOCENTE` y `SOLICITANTE`. El cierre devolvió `204` y la sesión anterior dejó de autorizar el acceso.
- Contrato, pruebas y procedimiento en el [informe de la fase 2B](cierre_fase_2b.md).

## Avance del frontend — Fase 2C validada

- El login de SIGI muestra las cinco identidades ficticias aprobadas. Angular envía solo el alias, usa la sesión y CSRF del backend y verifica el contexto mediante `/private/me`. El layout muestra el nombre y los roles para información, sin conceder permisos.
- El módulo carga una bienvenida provisional sin consultar el CRUD antiguo. El frontend y el proxy de desarrollo se limitan a loopback; el adaptador WSO2 sigue separado.
- Validación automatizada: compilaciones `local` y `wso2` correctas, 19 pruebas aprobadas y recorrido en navegador mediante el proxy con API simulada.
- **Validación manual con la integración real:** el equipo probó Angular, Spring Boot en modo mock y Oracle XE 21c en el navegador. Confirmó que la interfaz del login ESPE se visualiza correctamente, conserva el diseño de SIGI y que el inicio de sesión integrado funciona satisfactoriamente.
- Alcance, pruebas y procedimiento de verificación manual en el [informe de la fase 2C](cierre_fase_2c.md).

## Avance del backend — Fase 3A validada

- Portafolio de solo lectura: listado paginado y detalle de participaciones propias en `/api/v1.0/private/me/participations`. Incluye proyectos directos, libros, publicaciones, grupos y redes, con los estados registrados y sin reglas de elegibilidad.
- Solo el perfil local `mock` publica las rutas. Según la política provisional aprobada, `DOCENTE` concede `VIEW_OWN_PARTICIPATIONS`; el backend resuelve el titular desde la sesión y lo exige en cada consulta.
- JPA escanea las tres entidades de identidad y las nueve de investigación. El CRUD antiguo sigue inactivo. Se conservan `TESIS_APP_RO`, Flyway deshabilitado, `ddl-auto=none` y SQL init `never`.
- **Pruebas automatizadas locales:** 75 aprobadas. A las 73 pruebas previas con H2 y mocks se añadieron dos regresiones del `403`, con MockMvc y HTTP contra Tomcat embebido. Ninguna se conectó a Oracle.
- **Integración manual en Oracle XE 21c:** tras la corrección, el equipo confirmó con Angular, Spring Boot, `TESIS_ESPE` y `TESIS_APP_RO`: `200` para el listado y el detalle propios del docente, `404` para una participación ajena, `200` en `/private/me` y `403` en el portafolio para la misma sesión de Paula Analista, y `401` sin sesión. Oracle 19c no se validó.
- **Corrección HTTP:** Tomcat volvía a despachar a `/error` tras `sendError(403)` y Spring Security reemplazaba el estado por `401` en ese segundo despacho anónimo. El backend ahora responde directamente `403` al denegar el portafolio. El `503` simulado, el `404` indistinguible para un ID inexistente y la cobertura de las cinco categorías por separado se verificaron en la suite automatizada.
- Véanse el [plan aprobado](plan_fase_3a.md) y el [informe de cierre](cierre_fase_3a.md), que incluye cómo verificar los endpoints con Oracle.

## Avance del frontend — Fase 3B implementada y verificada localmente

- `/certificados` muestra el portafolio propio con filtros, paginación y orden en el servidor. El detalle por categoría se abre en un diálogo y conserva la consulta del listado al cerrarlo.
- El frontend conserva en memoria `VIEW_OWN_PARTICIPATIONS` desde `/private/me`. Una identidad sin permiso mantiene su sesión y ve acceso no autorizado dentro de SIGI; el backend sigue siendo responsable de la autorización y la titularidad.
- El equipo comprobó el funcionamiento general con Angular, Spring Boot y Oracle XE 21c. La revisión detectó el recorte del selector de tamaño y las etiquetas turquesa de funciones.
- Ajustes verificados localmente: el panel del paginador ahora se monta en `body`, fuera del contenedor que lo recortaba, y mantiene las opciones `10`, `20` y `50`; las etiquetas usan la paleta neutra de SIGI sin modificar los textos. Pasaron **47 pruebas Angular**. El resultado visual queda para revisión en el entorno integrado. Véanse el [plan de 3B](plan_fase_3b.md) y el [informe de cierre](cierre_fase_3b.md).

## Avance del backend — Fase 4A implementada y validada

- Seguimiento de solo lectura en `GET /api/v1.0/private/me/certificate-requests` y su detalle `/{requestId}`: listado paginado, filtro opcional por participación, estados históricos y resumen de certificado cuando existe.
- El perfil local `mock` concede provisionalmente `VIEW_OWN_INTERNAL_REQUESTS` a `DOCENTE`, de forma independiente del permiso del portafolio. El backend obtiene al titular de la sesión y limita cada consulta a `ID_CASO IS NULL`. Los recursos ajenos, externos e inexistentes comparten el mismo `404`.
- Las proyecciones leen `SOLICITUD_CERTIFICADO` y los metadatos de `CERTIFICADO`. Se mantiene la cuenta `TESIS_APP_RO`, la configuración de solo lectura y la exclusión del CRUD de plantilla.
- **Pruebas automatizadas locales:** 99 pruebas de backend aprobadas con H2 y mocks, incluida la regresión del `403` en Tomcat embebido y las pruebas del portafolio. Esta suite no se conectó a Oracle.
- **Validación manual en Oracle XE 21c:** con Angular, Spring Boot y `TESIS_APP_RO`, Carlos Andrade Demo obtuvo `200` en `/private/me` con los tres permisos de consulta y `200` en el listado y el detalle. Se consultó una solicitud interna existente (`1`, participación `8`, `EMITIDA`), en una sola página, con el certificado asociado `DEMO-INT-1` y fecha de solicitud con offset `-05:00`. Las demás comprobaciones manuales de acceso realizadas dieron los resultados esperados. Oracle 19c no se probó.
- La fase sigue siendo exclusivamente de lectura: no se habilitaron la creación de solicitudes, la emisión de certificados ni la descarga PDF. Véase el [informe de cierre de 4A](cierre_fase_4a.md).

## Avance del módulo — Fase 4B implementada y validada en entorno aislado

- `POST /api/v1.0/private/me/certificate-requests` registra una solicitud propia `REGISTRADA` únicamente en H2 en memoria, sin caso, revisión ni emisión. El mismo par devuelve la solicitud interna existente; si es externa, responde `409`. La restricción única resuelve carreras y la segunda petición recupera el resultado después del rollback en una nueva transacción.
- `CREATE_OWN_INTERNAL_REQUEST` solo se concede al docente en el entorno explícito de pruebas. El mock habitual usa `TESIS_APP_RO`, conserva el portafolio y el seguimiento de lectura y no publica el `POST`; la ruta tampoco se publica en WSO2.
- Angular permite consultar solicitudes existentes y muestra si la recepción no está habilitada. En pruebas ofrece confirmación, protección contra doble envío y reintento para la misma participación.
- **Pruebas automatizadas locales:** 124 pruebas de backend, 61 de Angular y compilaciones `local` y `wso2` aprobadas. El recorrido automatizado en Brave confirmó `409` para la vía externa, `201` al registrar y `200` al repetir, con recuperación de la misma solicitud tras recargar.
- **Validación manual:** el usuario confirmó el arranque del sandbox Angular + Spring Boot + H2. Carlos Andrade ingresó al portafolio sintético, registró la participación `42` con estado `REGISTRADA` y recuperó la misma solicitud al recargar y repetir el registro, sin duplicarla. La participación `44` mostró el conflicto por otra vía y Paula Analista no pudo registrar. Las escrituras se limitaron a H2; no se utilizó el Oracle histórico `TESIS_ESPE` para escribir. Véase el [informe de cierre](cierre_fase_4b.md).

## Funcionalidades verificadas en Oracle

- Consultas de docentes y proyectos.
- Consultas de libros y publicaciones.
- Pertenencia a grupos y redes.
- Proyectos asociados a departamentos.
- Registro de solicitudes internas.
- Emisión de certificados internos.
- Casos administrativos con varias solicitudes.
- Asignación de analistas.
- Revisiones y resoluciones administrativas.
- Emisión de certificados externos.
- Resolución de observaciones.
- Cierre de casos administrativos.
- Asociación del certificado con el firmante.

Las pruebas de SQL fueron ejecutadas correctamente
en DBeaver. Esto no implica que estas funcionalidades
ya estén programadas en Spring Boot o Angular.

## Estado administrativo tras los ensayos

- 1 caso administrativo cerrado.
- 4 solicitudes individuales.
- 4 revisiones administrativas.
- 3 certificados emitidos.

Los scripts reservados para la demostración del tutor
todavía no deben ejecutarse.

## Decisiones confirmadas

- Cinco categorías certificables: proyectos, libros,
  publicaciones, grupos y redes de investigación.
- Las actividades no siempre requieren proyecto asociado.
- No todas requieren proyecto liquidado.
- Un certificado por participación seleccionada.
- Login de Mi ESPE simulado.
- Solicitudes internas sin caso administrativo.
- Solicitudes externas agrupadas por caso.
- El analista puede resolver sin segunda aprobación.
- Un único director firmante activo.
- Firma digitalizada almacenada como imagen BLOB.
- Historial de firmantes y versiones de firma.
- PDF generado para descarga, no almacenado en Oracle.
- Departamentos consultados mediante participaciones
  de sus docentes.
- No se agregó estado laboral a persona.

## Pendientes institucionales

- Criterios definitivos de elegibilidad por categoría.
- Definición exacta del contenido de cada certificado.
- Integración real con Mi ESPE.
- Validación de la plantilla institucional del PDF.

No presentar decisiones provisionales como requisitos
institucionales aprobados.

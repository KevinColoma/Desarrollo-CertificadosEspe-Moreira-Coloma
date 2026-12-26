
# Estado actual — Sistema de Certificados ESPE

## Certificados v6, vista previa, firma y panel ampliado — H2 sintético, 2026-12-26

- **Certificados internos y externos (`research-demo-v6`)**: párrafo «Se certifica que…»
  con docente y departamento, tabla ejecutiva de registros (proyectos, libros,
  publicaciones/artículos, grupos y redes) con características por categoría,
  funciones, período y estado; totales por tipo; encabezado de tabla repetido en
  cada página, filas sin cortar, ajuste de palabras y modo compacto desde 13
  filas. La falta de firma se marca como «Firma por confirmar».
- **Vista previa y firma**: `POST .../grouped-certificates/preview` no persiste ni
  emite; `POST .../generate` emite y adjunta la imagen sintética de firma.
  `GET .../requests/{requestId}/certificate-preview.pdf` y
  `.../certificate.pdf` separan vista previa y descarga final del flujo externo.
  La UI abre un diálogo con visor PDF embebido (vista previa) y descarga solo al
  pulsar **Descargar PDF**. La firma interna corresponde al Director de
  Investigación (`7602`); la externa conserva la confirmación del director.
- **Bandeja del director**: al pulsar **Revisar y firmar** se consultan
  `GET /private/director/pending-signatures/{caseId}/requests/{requestId}` y su
  `preview.pdf`; se muestran caso, solicitante, participación, funciones, período,
  aclaración, historial de revisiones y vista previa sin firma. La confirmación
  mantiene la protección por `expectedReviewId`.
- **Panel de dirección**: además de los tres KPI de proyectos y su dona, se añaden
  las cinco categorías de producción (proyectos, libros, publicaciones, grupos y
  redes) con indicadores de cobertura, la **producción por departamento**, las
  **publicaciones por año** y por **cuartil**.
- **Datos sintéticos ampliados**: nombres realistas de docentes y autoridades,
  departamentos por persona, 12 publicaciones adicionales, 5 libros, 3 grupos y
  2 redes con participaciones, además de los 8 proyectos existentes (sin cambiar
  sus identificadores ni los escenarios previos). El departamento de las
  categorías no-proyecto se atribuye por `PERSONA.departamento` y se cuenta por
  actividad distinta.
- **Validaciones preventivas**: fecha de recepción con máximo actual y validación
  en vivo; correo `.test`, campos sin solo espacios, contadores de caracteres y
  botones deshabilitados mientras el formulario es inválido; confirmación de
  decisión y aclaración deshabilitadas hasta completar los campos obligatorios;
  mensaje explicativo cuando el solicitante ya tiene solicitudes registradas.
- **Configuración de pruebas**: `build.gradle` fija UTF-8 en compilación y JVM
  para que los fixtures y literales acentuados se comporten igual en Windows y
  Linux. Pruebas focalizadas nuevas: `GroupedCertificateV6LayoutTest` y
  `directorSeesRelevantDetailAndUnsignedPreviewBeforeConfirmingSignature`.

## Campana de notificaciones — solo H2 sintético, 2026-12-13

Se incorporan avisos derivados del flujo externo existente: pendientes de firma
para `director-demo` y confirmaciones de firma solo para el analista responsable.
Se reutilizan la bandeja y los recibos de firma; no cambian estados, PDF, firma
ni permisos. Solo se persiste la lectura por actor/solicitud en una tabla H2.
Angular comparte un sondeo cada 15 segundos, cancela al cambiar sesión y ofrece
acciones hacia firmas/caso y lectura explícita. Sin campana en otros roles,
Oracle ni builds normales; sin dependencias nuevas.
Validación focalizada: **9 pruebas backend aprobadas**, **21 Angular
satisfactorias** (Karma con cierre asistido), build correcto y recorrido
completo real de dos sesiones independientes: avisos automáticos sin recarga,
navegación, PDF y lectura con contador cero. **Ocho comprobaciones visuales**
de director/analista, claro/oscuro y escritorio/móvil, sin interpolaciones.
Se mantienen dashboard 8/4/4 y datos anteriores. Sin reiniciar servicios del
usuario ni realizar commits.
[Detalle, demostración, archivos y pruebas](notificaciones_h2.md).

## Dashboard del director — ocho proyectos y dona H2, 2026-12-13

El fixture exclusivo `syntheticPdfDemo` conserva 8801/8802 y seis proyectos
adicionales sin participaciones ni actividades vinculadas: **8 proyectos**.
Se retiran del fixture únicamente 8810/8816, sin ejecutar borrados en servicios activos.
Departamentos exactos: Computación 2, Mecánica 2, Eléctrica 2, Seguridad 1 y Exactas 1.
Estados: cuatro EN_EJECUCION, dos CERRADO y dos LIQUIDADO.
El último ajuste cambia únicamente el estado del proyecto adicional 8811;
conserva fechas, observación y relaciones. No se deducen estados desde las fechas.
Los tres KPI existentes siguen calculándose en backend: **8 / 4 / 4**;
EN_CIERRE no se incluye en finalizados ni en ejecución. No cambia el contrato API.
Se conserva la dona SVG y su diseño: 25 % por cada departamento de dos proyectos
y 12,5 % por cada departamento de uno (100 %), sin cambios de código o estilos.

Validación focalizada del ajuste 8/4/4: **4 pruebas backend aprobadas**,
incluida preservación exacta de registros/snapshot, y **11 Angular satisfactorias**
(Karma con cierre asistido). La verificación visual claro/oscuro y escritorio/móvil
corresponde a la reducción anterior a ocho proyectos; no se repite al cambiar solo
un estado. La prueba dinámica sigue verificando EN_CIERRE.
Sin cambios de Oracle, DBML, certificados, permisos, flujos ni copia compartida.
No se reinician servicios: el fixture actualizado se carga en el próximo arranque
del laboratorio que realice el usuario.
[Distribución, archivos y evidencias](../../frontend/README.md#dashboard-del-director--h2-sintético-2026-12-13).

## Limpieza visual H2 — modal de firma y etiquetas PDF, 2026-12-13

Se retira únicamente el aviso «Simulación H2: esta acción…» del modal de firma.
Los PDF interno agrupado y externo muestran las etiquetas legibles de proyectos
directos/vinculados, sin códigos entre paréntesis. No cambian estados almacenados,
permisos, firma, dashboard ni avisos del PDF. Se conservan los snapshots históricos.
**26 pruebas backend aprobadas y 9 Angular satisfactorias**, con cierre asistido
de Karma; sin suites generales ni reinicios de servicios.
[Archivos y alcance](entrega_tutor_2_h2.md#limpieza-visual-posterior--modal-y-etiquetas-de-estados).

## Ajuste localizado — estado del proyecto en PDF externo, 2026-12-13

El PDF externo añade el estado almacenado del proyecto directo o de cada
proyecto vinculado, con la misma etiqueta/código de v5. Usa una variante de
renderizado `research-demo-v4-external-state-v1` sobre el HTML v4 intacto, sin
duplicar plantilla/motor ni inferir estados desde fechas. Flujo externo,
firma simulada, permisos y generación interna conservados.
**48 pruebas PDF focalizadas aprobadas**, sin suites generales ni reinicio de
servicios del usuario. [Detalle y archivos](entrega_tutor_2_h2.md#ajuste-posterior--estado-del-proyecto-en-el-pdf-externo).

## Ajustes del tutor — entrega 2/2, 2026-12-13 (solo H2)

En `syntheticPdfDemo` el **analista** registra el correo externo y queda
automáticamente asociado a su caso. Reutiliza atención, revisión, aclaración,
segunda revisión e historial existentes. EMITIR deja **APROBADA / pendiente
de firma**, sin certificado/PDF; únicamente `director-demo` confirma la firma
**simulada**, con recibo de actor/fecha exclusivo H2, y la solicitud pasa a
EMITIDA. El analista descarga y cierra cuando todas están resueltas; una firma
pendiente impide cerrar. El director ya no registra, asigna ni revisa como analista.

Menú del director: dashboard con KPI backend y gráfico por departamentos
ficticios, más bandeja de pendientes de firma. Modales PrimeNG acotados,
responsive y protegidos contra reapertura durante el cierre. Generación interna
agrupada/directa y plantillas v4/v5 conservadas.

Esta demostración sustituye el recorrido externo descrito en hitos anteriores.
**Discrepancia deliberada** con la nota V2 «sin segunda aprobación» y con la
regla general anterior: la confirmación del director se incorpora solo por la
retroalimentación del tutor para H2. APROBADA ya existe en V2; DBML, Oracle y
scripts institucionales no se modifican.

Validación: **104 pruebas backend focalizadas aprobadas**, **110 casos Angular
satisfactorios** con cierre asistido de Karma, build correcto y recorrido real
Brave/Angular/H2 propio en puertos efímeros, incluidos PDF externos e interno
agrupado y modales desktop/móvil. Servicios manuales, copia independiente y
GitHub sin intervención. [Informe, archivos y guía manual](entrega_tutor_2_h2.md).
**Entrega finalizada; no se avanza a Oracle ni a otras funcionalidades.**

## Ajustes del tutor — entrega 1/2, 2026-12-12 (solo H2)

El proyecto original incorpora generación interna **directa y agrupada**:
Mi portafolio → selección de proyectos/actividades → **Generar certificado** →
un solo PDF v5 (puede tener varias páginas). No exige ni crea solicitudes
previas. Usa cabecera/elementos/snapshot separados y exclusivos H2, con
titularidad, CSRF, unicidad por conjunto y reintento sin nueva emisión.
Muestra estados registrados de proyectos directos/vinculados; no inventa
liquidaciones. v4, endpoints e históricos se conservan; el externo no cambia.

Esta excepción del recorrido interno H2 sustituye su regla anterior de un
certificado por participación, **no** modifica V2 ni representa una migración
institucional aprobada. No se modificaron la copia `sigi-certificados-h2-demo`,
GitHub, Oracle ni servicios del usuario. Validación: 60 pruebas backend
focalizadas aprobadas, 34 aserciones Angular satisfactorias con cierre asistido
de Karma, compilaciones correctas y tres variantes reales en Brave con replay.
[Informe, archivos y límites](entrega_tutor_1_h2.md) y
[guía manual actualizada](../GUIA_DEMO_H2.md).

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

## Avance de la Fase 4C — instalación en SIGI4C y revisión 4C-BE-05B-PRE

- Los [artefactos de instalación](instalacion_esquema_4c.md) preparan el V2 sintético para `SIGI4C_OWNER`, las guardas de destino, las cuentas bloqueadas y el procedimiento como única vía de alta de `SIGI4C_REG`.
- El primer DDL con identity falló con `ORA-01031`. Los registros locales confirman el cierre posterior de `repair-owner-sequence`, `owner-lock` y `audit`. El equipo informó que completó `schema`, `verify-schema`, `interfaces`, `fixture` y `verify-fixture`. Reportó 17 tablas y tres solicitudes sintéticas en `SIGI4C`, 17 tablas y cuatro solicitudes históricas en `XEPDB1`, y las cuentas OWNER, RO y REG bloqueadas. Son conteos de control, no evidencia de integridad fila por fila.
- Se validó la captura actual de `PUBLIC` con 3.566 registros únicos. No se localizó una captura previa al primer DDL; la comparación histórica queda pendiente aunque la etapa `audit` terminó. La [reconciliación de la instalación](instalacion_esquema_4c.md#evidencia-reconciliada--4c-be-05b-pre) distingue los registros locales de los resultados reportados.
- **Backend 4C-BE-05B-PRE:** 173 pruebas locales aprobadas. Con Mock y WSO2, habilitar la configuración 4C conserva el datasource y gestor JPA históricos, no inicia Hikari ni publica el alta. `SIGI4C_RO` y `SIGI4C_REG` son cuentas distintas en una misma PDB `SIGI4C`; el backend sigue sin conexión al escritor. La asociación WSO2–`PERSONA` espera el contrato institucional. Véase el [informe de 05B-PRE](../../informe_4c_be_05b_pre.md).
- **Backend 4C-BE-05B.1:** principal WSO2 tipado con evidencia original de introspección inmutable y presentación separada por fuente. Los complementos no modifican el login ni las autoridades; una discrepancia explícita de sujeto rechaza la autenticación. `/private/me` conserva su DTO visual y los avisos de enriquecimiento no incluyen mensajes de excepción. Pasaron **125 pruebas específicas** y **206 pruebas locales completas**, sin Oracle ni WSO2 reales. No se modificaron Mock, la autorización HTTP, los repositorios históricos ni las cuentas. El vínculo con `PERSONA` y cualquier permiso de negocio siguen pendientes del contrato institucional. Véase el [informe de 05B.1](../../informe_4c_be_05b_1.md).
- **Backend 4C-BE-03B:** autorización independiente de host, puerto y servicio antes de construir los pools JDBC; sin autorización explícita, 4C habilitado falla de forma segura. RO y REG comparten el mismo destino canónico y conservan la guarda Oracle posterior. No se eligió un destino real ni se habilitaron conexiones o rutas. Pasaron **138 pruebas específicas** y **302 pruebas locales completas**. DNS, TLS y validación operativa siguen pendientes de revisión. Véase el [informe de 03B](../../informe_4c_be_03b.md).
- **Backend 4C-BE-06A:** recorrido HTTP de solicitudes con seguridad de sesión/CSRF, servicios y mapper existentes, adaptadores de lectura 4C y persistencia H2 aislada. Se extrajo un puerto mínimo de seguimiento, sin cambiar el SQL histórico ni sus conexiones. La simulación usa una sola base con accesos RO/REG diferentes y reemplaza solo la inserción PL/SQL por DML de prueba. Se comprobaron propiedad, permisos, seguimiento, idempotencia, carrera con rollback y recuperación en otra transacción. Pasaron **77 pruebas específicas** y **317 pruebas locales completas**, sin Oracle/WSO2 reales. El ensamblaje HTTP nuevo reside solo en pruebas; no se activó el POST en los perfiles normales. Véase el [informe de 06A](../../informe_4c_be_06a.md).
- **Backend 4C-BE-06B:** puente de lectura 4C y ensamblaje explícito con gestor JDBC RO y proxy transaccional local del servicio de seguimiento. Usa solo `Pools.read()`, no crea conexiones al construir y rechaza transacciones ambientales para evitar mezclas con JPA/REG. La regresión HTTP usa el ensamblaje real sin registrar componentes nuevos en los perfiles normales. Pasaron **75 pruebas específicas** y **336 pruebas locales completas**, sin Oracle/WSO2 reales. Se conservan SQL, DTO, seguridad, política de destino y guarda posterior; la integración operativa sigue pendiente. Véase el [informe de 06B](../../informe_4c_be_06b.md).
- **Backend 4C-BE-06C:** recorrido integral Mock → portafolio → registro → seguimiento sobre una sola base H2 por prueba, con identidades RO/REG separadas. El portafolio reutiliza `ParticipationReadQueries` y sus consultas/mapper existentes mediante un catálogo cerrado de esquemas; el host normal conserva la selección histórica. La fábrica JPA del portafolio es solo de pruebas, usa RO y no carga entidades históricas. Se verificaron las cinco categorías, propiedad, permisos, idempotencia y certificado; la configuración integral no es detectable como componente del host. Pasaron **66 pruebas específicas** y **350 pruebas completas**. Angular, Oracle y WSO2 reales no se modificaron ni conectaron. Véase el [informe de 06C](../../informe_4c_be_06c.md).
- **Backend 4C-BE-06D:** lector JDBC y ensamblaje explícito de identidad por RO, integrados con el catálogo y mecanismo Mock reales. Se retiró el doble de `IdentityQueryService` del recorrido integral y se corrigió el fixture para usar `PERSONA_ROL(ID_PERSONA, ID_ROL)` → `ROL`, conforme a V2. El host normal mantiene `IdentityQueryService` y su transacción JPA; no se registra un reemplazo global. Se probaron revalidación/revocación, personas sin roles docentes, datos inconsistentes, fallo JDBC y rechazo de transacciones ambientales. Pasaron **91 pruebas específicas** y **390 pruebas completas**, sin Oracle/WSO2 reales ni rutas nuevas. Véase el [informe de 06D](../../informe_4c_be_06d.md).
- **Backend 4C-BE-06E:** ensamblaje productivo explícito del portafolio por RO con fábrica JPA privada, sin entidades históricas, gestor global nuevo ni activación automática. Reutiliza `ParticipationReadQueriesImpl`, `ParticipationReadSchema.SIGI4C`, mapper y servicio existentes; sustituye la fábrica y el proxy manuales del entorno HTTP integral. La inicialización es síncrona, con dialecto explícito, metadatos JDBC deshabilitados y generación de esquema en `none`; se comprobó que construir y cerrar no solicita conexiones. Pasaron **194 pruebas específicas** y **412 pruebas completas**, incluidas las guardas y regresiones históricas, sin Oracle/WSO2 reales ni cambios Angular. Véase el [informe de 06E](../../informe_4c_be_06e.md).
- **Host local 4C-BE-06F:** launcher opt-in `sigi4cDemo` exclusivamente en classpath de pruebas, Tomcat en `127.0.0.1:18086`, una sola H2 efímera y accesos RO/REG sintéticos. Compone los ensamblajes de identidad, portafolio y seguimiento y el registro H2 existente, sin infraestructura histórica ni Oracle/WSO2 reales; `sigi4c.enabled=false`. Angular incorpora únicamente una configuración demo con proxy en `127.0.0.1:14206` y etiquetas sintéticas. Se comprobó el flujo por HTTP real y Brave, incluidos alta `201`, repetición `200`, recarga, aislamiento `404` y apagado ordenado. Pasaron **123 pruebas backend específicas**, **442 completas** y **63 Angular**; la compilación demo y la exclusión del launcher/H2 del JAR normal se verificaron. Véase el [informe de 06F y comandos de arranque](../../informe_4c_be_06f.md).
- **Preparación Oracle 4C-BE-06G:** composición integral explícita y no-web, deshabilitada por defecto, con acreditación RO/REG por lectura antes de devolver los cuatro servicios y cierre ante fallos. El host habitual rechaza la bandera operativa; no se añade launcher ni conector HTTP Oracle. Se comprueban guardas, grants, objetos y firma/privilegio del procedimiento sin ejecutarlo. REG ahora rechaza transacciones ambientales desde su ensamblaje. Pasaron **302 pruebas específicas** y **505 completas**, sin fallos/omisiones; la demo H2 volvió a pasar en Brave y el JAR normal sigue sin infraestructura H2. Angular y Oracle/WSO2 reales no se modificaron ni conectaron. Véanse el [informe de 06G](../../informe_4c_be_06g.md) y el [procedimiento pendiente de autorización](procedimiento_validacion_oracle_4c.md).
- **Orquestación pre-web 4C-BE-06H:** host alternativo explícito que valida autorizaciones, ejecuta 06G y después construye MVC/seguridad sin escaneo histórico. La API permanece cerrada durante el arranque; lectura no publica POST y registro exige referencia independiente. Se añadieron caducidad/revocación, cierre HTTP antes de persistencia y límites JDBC tipados para el host nuevo. Pasaron **293 pruebas específicas** y **544 completas**, sin fallos/omisiones; HTTP real sobre H2 ensayó fallos de contexto/listener y el smoke Brave de la demo volvió a pasar. `bootJar` conserva `CertificatesApplication` como entrada normal y excluye H2 sintético. No se modificó Angular ni se ejecutaron conexiones/ventanas Oracle; el GO real depende de transporte, autorizaciones y verificaciones pendientes. Véanse el [informe de 06H](../../informe_4c_be_06h.md) y el [procedimiento actualizado](procedimiento_validacion_oracle_4c.md).
- **Preparación documental 4C-OPS-A:** revisión offline de procedimiento, 06G/06H, configuración no secreta y archivo histórico; confirmadas marcas de auditoría y captura única de `PUBLIC`, sin acreditar el estado presente de Oracle. **A no puede cerrarse administrativamente; B permanece NO-GO** hasta confirmar identidad/endpoint, TCP/TLS, provisión protegida de RO, límites/recuperación y tratamiento de la evidencia histórica faltante. Se detallaron B solo RO y C REG por lectura, sin invocar el procedimiento ni usar IDs H2. Pasaron **17 pruebas estáticas offline**; las 544 de 06H no se reejecutaron. No se modificó código ni se ejecutaron conexiones, Docker, cambios de cuentas o ventanas B–E. Véase el [informe OPS-A](../../informe_4c_ops_a.md).
- **Inspección administrativa 4C-OPS-A2:** autorizada expresamente por el responsable en esta conversación; Docker local y consultas de metadatos desde `CDB$ROOT` con autenticación OS/SYSDBA, sin conectarse a XEPDB1 ni usar RO/REG. Observados SIGI4C `CON_ID=4`, DBID `1920191437`, GUID `61A7589F43EB011FE063020013ACF074`, `READ WRITE`, servicio `sigi4c` y publicación `127.0.0.1:1521`; identidad y conjuntos de 7 grants de sistema/20 de objeto coinciden con lo previsto. RO/REG permanecen `LOCKED/NONE`; OWNER `LOCKED/PASSWORD` e IDENTITY `LOCKED/NONE`. Interfaces válidas y fuente contrastada, sin invocar registro ni leer filas de negocio. TCPS 5500 observado es XDB/HTTP, no prueba TLS SQL. **A aún no puede cerrarse y B sigue NO-GO** por decisiones de transporte/endpoint, credenciales, límites y PUBLIC pendientes. Pasaron **17 pruebas estáticas offline**; no se modificó código, cuentas, configuración o datos ni se ejecutaron B–E. Véase el [informe A2](../../informe_4c_ops_a2.md).
- **Hito 1 / 4C-OPS-BCD, intento detenido:** autorización explícita B/C/D de lectura, TCP local y tratamiento de PUBLIC recibida; ventana registrada `2026-12-03 12:38:07–13:38:07 UTC`. La preparación B falló a las `12:49:26 UTC` en `PASSWORD SIGI4C_RO` con ORA-00988: error del generador temporal, 45 bytes frente al máximo 30 de Oracle 21c. **Sin login RO, sin C/D y sin recorrido funcional Oracle todavía.** Restitución administrativa y cierre confirmados: RO/REG `LOCKED/NONE`, OWNER `LOCKED/PASSWORD`, IDENTITY `LOCKED/NONE`, cero sesiones del laboratorio. Se preparó configuración Angular `sigi4c-oracle` aislada y selector LAB4C sin IDs; compilación correcta, pero no se inició contra Oracle. Las dos pruebas específicas del selector pasaron sus aserciones, aunque el comando quedó detenido por timeout de cierre (143), no una salida limpia. No hubo cambios Java del backend, grants, DEFAULT, datos o XEPDB1; E no autorizada. Corregir/validar la longitud offline y pedir autorización de reanudación, sin reintento automático. Véase el [informe BCD](../../informe_4c_ops_bcd.md).
- **4C-OPS-BCD, reintento detenido:** generador temporal corregido a 25 bytes ASCII alfanuméricos con validación previa; **10.000 muestras**, **24 entradas incompatibles** y **dos guardas previas a Oracle** verificadas offline. Después de nueva autorización explícita, ventana `2026-12-03 13:10:44–14:10:44 UTC`, la provisión `PASSWORD SIGI4C_RO` volvió a fallar con **ORA-00988** a las `13:11:07 UTC`, antes de desbloqueo/login. Corregir la longitud no bastó: la causa adicional de provisión sigue sin aislar; no atribuir exclusivamente el error a los 45 bytes del intento anterior. **B sin sesión, C/D no iniciadas**; cierre confirmado RO/REG `LOCKED/NONE`, OWNER/IDENTITY sin cambios y cero sesiones del laboratorio. Sin cambios de negocio, grants, DEFAULT, Angular o XEPDB1; E no ejecutada. No reintentar ni cambiar de canal automáticamente. Véase el [informe de reintento](../../informe_4c_ops_bcd_reintento.md).
- **Diagnóstico offline ORA-00988:** inspección del protocolo y documentación oficial 21c: PASSWORD de otra cuenta por DBA espera dos respuestas, ya presentes; el lote anterior no observaba prompts y la causa exacta sigue pendiente de prueba real. Se preparó conversión explícita de schema-only mediante `ALTER USER ... IDENTIFIED BY`, solo RO, en memoria/pipe de sesión administrativa local OS/bequeath, con cuenta inicialmente bloqueada, desbloqueo separado, acuses/guardas y restitución. **32 pruebas offline satisfactorias**, incluyendo 10.000 muestras y transporte hacia un doble Python local. Sin ejecutar Docker/SQL*Plus/Oracle ni modificar cuentas. La alternativa expone SQL con secreto al servidor: requiere revisión de trazas/auditoría y **nueva autorización específica**, no las ventanas anteriores. No se declara superado el bloqueo ni se inicia B/C/D/E. Véase el [informe de diagnóstico](../../informe_4c_ops_ora_00988_diagnostico.md).
- **Prueba aislada RO autorizada, bloqueada en preflight:** ventana `2026-12-03 13:48:29–14:03:29 UTC`. La sesión administrativa informó SYS/SYSDBA, OS, XE/SIGI4C y CON_ID 4, pero `NETWORK_PROTOCOL=NULL`; la guarda que exigía `beq` abortó con ORA-01476. **Cero contraseñas operativas generadas/enviadas, cero cambios de cuenta y cero intentos de login RO.** La revisión de trazas/auditoría no llegó a completarse; no se relajó la guarda ni se ejecutó ALTER USER. Cierre por lecturas a las `13:50:58 UTC`: RO/REG `LOCKED/NONE`, OWNER `LOCKED/PASSWORD`, IDENTITY `LOCKED/NONE`, cero sesiones. Falta acreditar un indicador real de canal local y completar revisión de exposición, sin otra provisión a ciegas. C/D/HTTP/Angular/E no iniciados. Véase la sección 9 del [informe de diagnóstico](../../informe_4c_ops_ora_00988_diagnostico.md).
- **Canal local diagnosticado por lectura autorizada:** ventana `2026-12-03 17:10:10–17:20:10 UTC`, cierre `17:17:40 UTC`. La sesión `282/45456` con `NETWORK_PROTOCOL=NULL` se correlacionó positivamente con adaptador Bequeath, servidor dedicado hijo de SQL*Plus, mismos UID/espacios y dos pipes compartidos con extremos opuestos; sin sockets ni lecturas incompletas y sin necesitar root. La exigencia literal `beq` no era válida como condición necesaria para esta instalación. **35 pruebas de política candidata y 32 del protocolo anterior pasan offline**; falta integrar la validación bifásica en el cliente operativo, sin aceptar NULL/banner por sí solos ni reutilizar evidencia histórica. Auditoría observada en modo mixto: `ORA_SECURECONFIG` incluye `ALTER USER`; permanece riesgo residual de registro que requiere decisión explícita antes de provisión. Cero contraseñas operativas, DDL/DML, cambios de cuenta o logins RO/REG. Estados finales originales y cero sesiones del laboratorio. C/D/E no iniciadas; siguiente integración offline y nueva autorización solo RO. Véase la sección 11 del [informe de diagnóstico](../../informe_4c_ops_ora_00988_diagnostico.md).
- **Preparación del cliente Oracle bifásico:** `database/4c/client/` reutiliza la política del diagnóstico en un SQL*Plus persistente, correlación repetida de la misma sesión viva, generación tardía de credenciales, transiciones verificadas, recuperación acotada y secuencia B/C/D con restitución entre fases. **47 pruebas nuevas satisfactorias** con proceso Python doble y pipes reales; no se reejecutaron las 67 previas. Adaptador stdin del host existente compilado para Java 17 y dos rechazos previos a Oracle comprobados, sin cambiar servicios Java. La preparación fue exclusivamente offline; la autorización y ejecución posterior se detallan a continuación y en el único [informe de integración real](../../informe_4c_oracle_integracion_real.md).
- **Primeras lecturas reales RO/REG y HTTP Oracle conseguidas:** nueva autorización B/C/D recibida, ventana `2026-12-03 18:12:51–18:57:51 UTC`, trabajo activo hasta `18:47:51`. B terminó correctamente a las `18:16:03` y C a las `18:16:28`: un intento JDBC por cuenta, destino SIGI4C e identidad/grants/objetos contrastados, lecturas LAB4C y restitución entre fases. IDs reales de personas: docente A `11`, docente B `12`, analista `13`; nueve participaciones sintéticas, ocho del docente A. D arrancó una vez 06G/06H y verificó `200` para identidad, portafolio, detalle y seguimiento; solicitudes existentes `1/REGISTRADA` y `3/EMITIDA`, certificado `LAB4C-CERTIFICADO`. **D parcial:** el supervisor intentó arrancar Angular con PATH `/usr/bin:/bin`, que no contiene el Node instalado por NVM; no se creó proceso Angular ni se ejecutó navegador. Se detuvo sin corregir/relanzar dentro de la ventana. JVM cerrada con exit 0; cierre Oracle verificado a las `18:23:07`: RO/REG `LOCKED/NONE`, OWNER `LOCKED/PASSWORD`, IDENTITY `LOCKED/NONE`, cero sesiones del laboratorio, sin incertidumbre ni reconexiones de recuperación. Ventana cerrada anticipadamente a las `18:25:03`. No hubo DML de negocio, invocación REGISTRAR_INTERNA, POST de solicitudes, E, cambios de grants/perfiles/auditoría o XEPDB1. Siguiente: corregir offline la ruta Node del supervisor y pedir nueva ventana D de lectura, sin repetir pruebas generales superadas. Véase el [informe único con evidencias reales y cierre](../../informe_4c_oracle_integracion_real.md).
- **Supervisor Angular corregido offline para retomar D:** Node absoluto configurable bajo NVM, entorno cerrado y mismo ejecutable para CLI/navegador. Se aisló además un timeout del parser: este proyecto usa Webpack y requiere sus señales de escucha y compilación, no `Local:`. **21 pruebas específicas satisfactorias** y arranque Angular real `sigi4c-oracle` con GET estático 200 y cierre/puerto liberado (`18:50:00–18:50:18 UTC`), sin backend, Docker u Oracle. No se modificaron servicios Java ni se repitieron suites backend/B/C. Consumidor D y lector acotado del candidato 11/8 preparados, sin activar registro. **Pendiente nueva autorización D de lectura**, incluida la comprobación REG de solicitudes previas y catálogo pertinente. E exige autorización independiente posterior; no hay POST, COMMIT, nuevo ID ni prueba de reinicio persistente. Véase el único [informe del primer registro persistente](../../informe_4c_primer_registro_persistente.md), que se actualizará con los resultados reales.
- **D real Angular → Spring Boot → SIGI4C completada:** nueva autorización solo lectura recibida, ventana `2026-12-03 19:11:16–19:41:16 UTC` (trabajo hasta `19:31:16`). Único recorrido real `19:12:43–19:13:16`, sin repetir B/C: Brave confirmó identidad lab-docente-a, ocho participaciones, detalle, seguimiento de dos solicitudes, recarga y logout; sin CREATE_OWN_INTERNAL_REQUEST ni intentos de POST de negocio. Origen Oracle contrastado por identidad y sesiones de pools; no H2. Par persona `11` / participación `8` revalidado como LAB4C-DOC-A/LAB4C-NEW: titularidad REG correcta, cero solicitudes previas internas/externas, UNIQUE UQ_SOL_PERSONA_PART, PK/FK/CHECK ENABLED/VALIDATED, identity y caso nullable; sin triggers de tabla observados. Disponible en esa lectura, sujeto a revalidación antes de E. Cierre dentro de ventana: JVM exit 0, Angular/Brave cerrados, RO/REG LOCKED/NONE, OWNER/IDENTITY sin cambios, cero sesiones, sin recuperación ni incertidumbre. **E pendiente de autorización independiente explícita:** procedimiento no invocado, sin COMMIT de negocio ni nuevo ID. Solo falta autorizar y verificar la primera escritura/persistencia; véase el [informe único del primer registro persistente](../../informe_4c_primer_registro_persistente.md).
- **E autorizada, detenida antes del POST:** aprobación independiente para un registro 11/8 y COMMIT, ventana `2026-12-03 22:27:31–22:57:31 UTC` (trabajo hasta `22:47:31`). Revalidación RO/REG y restricciones correctas, sin solicitud previa; host existente configurado con referencia E y catálogo exclusivo lab-docente-a=11. El único recorrido E (`22:38:13–22:39:29`) falló en la sesión/navegación Angular antes del envío: login técnico 204, contexto 200 y posterior 401; causa exacta aún no aislada. **Cero POST de negocio**, sin reserva de envío, REGISTRAR_INTERNA no invocado, sin COMMIT de negocio, nuevo ID o reinicio de persistencia. Lectura posterior confirmó el par sin solicitud y las dos internas anteriores intactas. No se cambió a HTTP directo ni se reintentó. Cierre: JVM exit 0, Angular/Brave cerrados, RO/REG LOCKED/NONE, OWNER/IDENTITY sin cambios, cero sesiones y sin recuperación/incertidumbre. Ventana cerrada anticipadamente; siguiente acción es aislar/probar offline la transición de sesión en modo registro antes de otra autorización E. D permanece acreditada. Véase el mismo [informe único](../../informe_4c_primer_registro_persistente.md).
- **Hito E completado y cerrado — solicitud Oracle 21:** tras corregir y probar la rotación repetida de sesión mock, la aprobación independiente `USER_EXPLICIT_E_SESSION_FIXED_11_8_20261204T085747Z` permitió un único POST desde Angular, `201 Created`, persona `11` / participación `8`, `REGISTRADA`, `ID_CASO NULL`, mediante REGISTRAR_INTERNA y COMMIT del servicio existente. Otras conexiones RO/REG confirmaron el registro y su persistencia después de **un único reinicio de Spring Boot en lectura**. Cierre real `2026-12-04T08:58:33.378705Z`: RO/REG LOCKED/NONE, cero sesiones, OWNER/IDENTITY sin cambios y sin recuperación. **No repetir E ni usar 11/8 para crear otra solicitud.** La comprobación HTTP adicional tras reinicio no llegó a ejecutarse por un conflicto de nombres Python; no invalida la persistencia JDBC acreditada. Los resultados globales `success=false` del supervisor se conservan intactos. Evidencia y cronología: [sección 12 del informe](../../informe_4c_primer_registro_persistente.md#12-última-e-autorizada--primera-creación-oracle-confirmada).
- **Incremento visible posterior, probado offline:** «Ver detalle de solicitud» desde la bandeja propia, reutilizando `InternalRequestService` y el GET de detalle ya existente. Muestra estado, participación, fechas e identificador/número/fecha del certificado emitido; diferencia una solicitud sin certificado y no ofrece emisión ni descarga ficticias. Cancela al cerrar/cambiar identidad, trata 401/403/404 y permite reintentar únicamente la consulta. **14 verificaciones Angular** y recorrido real Angular/Brave contra API doble con el certificado sintético existente `SYNTHETIC-6A-CERT`; cero POST de negocio. Karma informó 14/14 pero requirió SIGTERM del launcher para terminar, no una salida nativa 0; el recorrido visible cerró normalmente. El error auxiliar Python se corrigió en `database/4c/client/post_restart_http.py`, aislando la comprobación con `send_http` y **5 pruebas focalizadas sin red**. No se tocaron evidencias ni se contactó Oracle. Detalle en la [sección 13 del mismo informe](../../informe_4c_primer_registro_persistente.md#13-cierre-de-e-y-siguiente-incremento-de-consulta--offline).
- **Consulta real de fichas 21/3, ventana de lectura cerrada:** autorización `USER_EXPLICIT_REQUEST_DETAIL_RO_21_3_20261204T093724Z`, `09:37:24–09:52:24 UTC` del 2026-12-04, trabajo hasta 09:47:24. Los GET Angular de **21/REGISTRADA/sin certificado** y **3/EMITIDA/certificado 1/LAB4C-CERTIFICADO** dieron 200 y sus DTO coincidieron exactamente con una conexión RO independiente. Permisos exclusivamente de lectura, cero intentos de negocio o PDF. La ficha 3 se retiró por una carrera al reabrir el diálogo antes de finalizar el cierre anterior; no se acreditan estabilidad visual final, recarga o logout técnico. Se conserva `success=false`. Cierre completo a las **09:38:16.448672 UTC**, dentro de ventana: JVM/Angular/Brave cerrados, RO/REG LOCKED/NONE, cero sesiones y sin reconexión de recuperación. No se reabrió Oracle para repetir el recorrido; véase la sección 14 del informe.
- **Siguiente funcionalidad implementada offline: «Mis certificados emitidos».** Reutiliza bandeja, permiso y diálogo; GET de solicitudes con `issuedOnly=true`, filtro de estado EMITIDA aplicado en servidor antes de paginar y al contar, tanto en JPA como en el adaptador SIGI4C. Conserva titularidad, vía interna y contrato sin filtro; no es una regla ni operación de emisión. La carrera visual se reprodujo sin Oracle y se corrigió bloqueando reapertura hasta `onHide`, con restauración de foco. **28 pruebas backend de lectura** y **19 verificaciones Angular** aprobadas; recorrido Brave completo con datos sintéticos, dos fichas consecutivas, recarga, catálogo filtrado, detalle y logout. Karma precisó cierre asistido tras informar 19/19. Al cerrar ese incremento aún faltaba probarlo contra Oracle, y no se había generado ni descargado PDF. Véase la sección 15 del informe y la validación posterior a continuación.
- **Validación real posterior completada — detalle y certificados emitidos:** nueva aprobación `USER_EXPLICIT_ISSUED_DETAIL_RO_21_3_20261204T161903Z`, inicio `2026-12-04T16:19:03.204488Z`, trabajo hasta 16:29:03 y cierre máximo 16:34:03. Angular/Brave mostraron **solo 3/EMITIDA/LAB4C-CERTIFICADO** en el catálogo; 21/REGISTRADA quedó excluida y siguió accesible desde solicitudes. Los detalles coincidieron íntegramente con la lectura RO independiente. `size=1` devolvió primero 21 sin filtro (3 solicitudes/3 páginas), pero primero 3 con filtro (1 certificado/1 página); página filtrada siguiente vacía, mismos totales y filtros por participación coherentes. Cierre/reapertura inmediata del diálogo, recarga y logout 204 satisfactorios; solo permisos de consulta. Resultado global **success=true**, cero negocio/PDF, sin repetir B/C/D/E. **Cierre Oracle 16:19:40.344189Z:** RO/REG LOCKED/NONE, cero sesiones, pools/JVM/Angular/Brave cerrados, sin recuperación. Evidencia `/tmp/opencode/sigi-issued-live-DtVOmuvx/`; sección 16 del informe. Esta aprobación está cerrada, no permite nuevas consultas.
- **Avance PDF exclusivamente offline:** metadatos inmutables y mapper MapStruct desde el DTO existente, solo para EMITIDA con certificado completo; plantilla HTML técnica `metadata-v1` con escape y CSP, sin firma, logos ni texto certificante. **21 pruebas nuevas aprobadas** y exportación sintética en Brave: PDF A4 de una página, metadatos/offsets y marca **SIN VALIDEZ INSTITUCIONAL** preservados, sin peticiones de red. No hay endpoint, botón de descarga ni generador PDF institucional activado; el motor Brave se usa solo en pruebas. No se renderizaron datos Oracle reales. Evidencia `/tmp/opencode/sigi-pdf-preview-pr2t31bd/`; sección 17 del informe.
- **Flujo PDF técnico Spring Boot → Angular completado, solo H2 sintético:** nueva dependencia OpenHTMLtoPDF **1.2.4** aprobada expresamente, con PDFBox **3.0.8**, compilada/probada en Java 17. Reutiliza modelo, mapper y renderer existentes; genera bytes en memoria, sin Brave como motor, archivos de servidor ni BLOB PDF. El host H2 existente incorpora el modo opt-in `--synthetic-pdf`, perfiles `mock,synthetic-pdf`, sin servicio/controlador de altas. Nuevo GET protegido `.../certificate-requests/{requestId}/technical-preview.pdf`, sin parámetros de contenido; titularidad/capacidad desde la consulta existente, solo EMITIDA con certificado, MIME application/pdf, nombre numérico seguro y no-store/nosniff. No se registra la descarga en los hosts normales/Oracle/WSO2. Angular usa su mismo servicio y detalle, Blob validado y URL temporal; la acción **«Descargar vista previa técnica PDF»** solo se compila en `synthetic-pdf`.
- **Validación concreta de ese flujo:** **48 casos backend** focalizados y **30 verificaciones Angular** aprobados. El recorrido final completo H2/Angular descargó un PDF técnico de **14.097 bytes, A4/una página**, igual byte a byte a la respuesta Spring, con datos sintéticos y marca **SIN VALIDEZ INSTITUCIONAL**. Se comprobaron solicitud no emitida sin acción y logout 204; JPA/H2/Angular/Brave cerrados y puertos libres. Hubo intentos previos fallidos de instrumentación/arranque; se conservan y no se cuentan como éxitos ni se afirma una sola invocación del runner. Karma precisó SIGTERM tras 30/30. Evidencia final `/tmp/opencode/sigi-technical-pdf-flow-0GhknU/`; sección 18 del informe. No hubo Oracle, emisión, cambios de estado, registro de solicitudes o grants.
- **Contrato histórico y paquete para tutor, exclusivamente offline:** fuentes contrastadas y procedencia por categoría en la **sección 19 del informe existente**. V2 conserva IDs de solicitud/participación/firmante e identificador/fecha de emisión, pero no plantilla, snapshot ni hash del contenido; no se encontró texto certificante o plantilla institucional aprobados en las fuentes revisadas. Los logos del shell no prueban autorización para el PDF. El fixture 4C referencia un firmante INACTIVO, sin que esta inspección pruebe su estado Oracle actual.
- **Implementación útil acotada:** `CertificateHistoricalReadData` y `CertificateHistoricalReadAssembler` reutilizan el DTO de seguimiento, su mapper, el detalle de participación y `OwnResourceAccess`. Sin bean, repositorio, SQL, endpoint, imágenes o conexión con el generador. Verifican FK exactas, titularidad/vía interna, categorías y campos estructurales; permiten el firmante referenciado INACTIVO. Devuelven **hechos con datos actuales**, no un documento institucional, con cuatro evidencias pendientes explícitas: contenido, vínculo histórico de plantilla, snapshot/evidencia equivalente y firma autorizada. **40 pruebas nuevas** aprobadas en una ejecución final focalizada, sin repetir PDF/Angular/B/C/D/E; no hubo BD, DML, Oracle, Docker, BLOB o PDF. Evidencia `/tmp/opencode/sigi-historical-read-final-3q6bqsxt/`.
- **Demo manual H2 unificada, posterior a esos hitos:** `syntheticPdfDemo` ahora reúne registro, evaluación de escenario, certificado sintético, seguimiento y PDF en una misma H2. Reutiliza POST/servicio/transacción/modelos/descarga existentes; el constructor normal de registro sigue sin emisión. **8104** demuestra emisión y **8105** permanece REGISTRADA sin certificado; no son criterios institucionales. Fallo de emisión revierte solicitud y certificado juntos; una descarga fallida no revierte una emisión confirmada. Reintentos recuperan el mismo par sin reevaluar. Nueva composición `technical-v2` con datos actuales sintéticos, espacios vacíos de logo/firma y aviso **SIN VALIDEZ INSTITUCIONAL**; `metadata-v1` se conserva. La imagen privada de referencia se excluye de Git y del PDF.
- **Corrección visual y validación focalizada:** eliminada solo la transición de fondo de los dos filtros del portafolio, conservando borde/foco. Ocho combinaciones claro/oscuro, abierto/cerrado verificadas antes/después en navegador propio sin escrituras; **20 pruebas backend nuevas** aprobadas (Gradle nativo 0), **8 Angular nuevas** con aserciones satisfactorias pero cierre asistido de Karma, compilación `synthetic-pdf` correcta. Sin suites generales, Oracle, Docker, B/C/D/E ni cambios de dependencias. Respaldo selectivo previo y detalle de archivos/evidencias en la **sección 20 del informe existente**; [guía manual vigente](procedimiento_validacion_oracle_4c.md#14-demo-manual-unificada-h2--sin-oracle). No se detuvieron los servicios manuales: el usuario debe reiniciar su backend cuando acepte restablecer H2.
- **Revisión visual posterior:** resuelto el parpadeo residual de borde/aro desactivando la transición únicamente en los dos filtros, sin retirar el foco. **24 combinaciones** verificadas (ambos temas, selección, abierto/enfocado/cerrado), filtros HTTP funcionales. Interfaz con un solo distintivo «Modo demostración · Documentos no oficiales», textos habituales y referencias secundarias, sin cambiar datos ni reglas 8104/8105. Nueva propuesta `research-demo-v3`: encabezado ESPE, título CERTIFICADO, párrafos por categoría, período propio, firma vacía y aviso breve visible en el pie; logos/autoridades sin incorporar. **48 pruebas backend** aprobadas, **76 aserciones Angular** satisfactorias con cierre asistido de Karma (incidencia de teardown de diálogos corregida y 30 casos focalizados posteriores sin ese error), build correcto. Captura/PDF y archivos en la sección 21 del informe. Sin Oracle/Docker, cambios transaccionales o permisos. La revisión y aprobación visual manual siguen pendientes del usuario; no se reinició su H2.
- **Refinamiento PDF v4, solo académico:** tras la comprobación manual positiva de filtros/interfaz/8104, se incorporaron los dos logos y el fondo existentes, autorizados por el usuario **solo para la vista previa**. Recursos de classpath con lista cerrada; originales sin duplicar/modificar. Fondo centrado/proporcional a toda A4, comprimido en memoria para mantener 1 MiB. Encabezado ESPE/UGI y «Sangolquí, {fecha de emisión}» en una línea, sin cambiar fecha/modelo/reglas. Versiones anteriores conservadas, firma vacía y aviso de demostración. **48 pruebas backend focalizadas aprobadas**, 11 aserciones Angular de descarga satisfactorias con cierre asistido de Karma; PDF 8104 de 983.421 bytes inspeccionado visualmente. Sección 22 del informe. Servicios del usuario sin cerrar/reiniciar; nueva revisión visual pendiente, sin Oracle ni cambios funcionales.
- **Flujo externo H2 — incremento 1 completado:** fixture con casos/revisiones, dominios V2 y FK compuestas; caso 9601 incorporado sin alterar solicitud 9103. Exdocente 7701 sin login/roles y participaciones 8301–8303 libres. Cuatro identidades nuevas de recepción/director/dos analistas, con matriz provisional de capacidades en backend limitada al host H2; `director-fernando` sigue sin permisos administrativos. Extensión mock vacía por defecto, sesión/CSRF y denegación global conservadas. **No hay endpoints ni operaciones administrativas**; el guard probado valida capacidades, no asignación de casos. 60 pruebas backend focalizadas aprobadas, dos aserciones Angular del selector con cierre asistido de Karma y build correcto. Internos 8104/8105, consultas y PDF v4 verificados sin cambios de lógica/plantilla. Sin Oracle/Docker o reinicios del usuario. Archivos, identidades, capacidades y evidencias en [§9 del plan externo](../../plan_flujo_externo_h2.md#9-incremento-1-realizado--base-h2-y-capacidades-provisionales). **Detenido antes del incremento 2.**
- **Flujo externo H2 — incremento 2 completado, pendiente prueba manual:** recepción por `recepcion-demo`, búsqueda exacta del exdocente 7701 y selección 8301–8303; alta JDBC atómica de caso RECIBIDO y tres solicitudes REGISTRADA. Consulta de confirmación restringida a identidad registradora + UUID + caso, sin acceso general. Recibo técnico exclusivamente H2 para remitente/replay/creador, sin modificar Oracle ni las capacidades previas. Sesión/CSRF, titularidad, unicidad global, dos carreras concurrentes y rollback intermedio/final verificados. **81 pruebas backend aprobadas**, 12 casos Angular satisfactorios con cierre asistido de Karma, build correcto. Sin alterar 8104/8105 ni PDF v4, sin Oracle/Docker o reinicios del usuario. [§10 del plan externo](../../plan_flujo_externo_h2.md#10-incremento-2-realizado--recepción-manual-y-registro-atómico) contiene archivos, límites y pasos exactos de arranque/prueba. **No avanzar a asignación, revisión ni otras operaciones hasta comprobación personal y nueva autorización.**
- **Flujo externo H2 — incremento 3 completado, pendiente comprobación visual:** el usuario aceptó el incremento 2 y confirmó manualmente el caso 7701 con sus tres participaciones. Se añadieron bandejas/detalle administrativo, asignación por `director-demo` y comienzo de atención por el analista asignado: RECIBIDO → ASIGNADO → EN_REVISION. Scope `id_analista=persona autenticada` en listados/conteos/detalles/participaciones/comandos; segundo analista aislado. Nueva capacidad H2 `START_ASSIGNED_EXTERNAL_CASE`, sin habilitar resoluciones. Fechas backend, transacciones, bloqueo, revalidación de analista, replay sin sobrescritura y rollback probados; solicitudes siguen REGISTRADA. Recuperación desde HTTP al recrear Angular, sin usar el recibo de recepción. **102 pruebas backend aprobadas**, 31 casos Angular satisfactorios con cierre asistido de Karma y build correcto. Sin Oracle/Docker, cambios del fixture/PDF/lógica interna ni reinicios de servicios del usuario. [§11 del plan externo](../../plan_flujo_externo_h2.md#11-incremento-3-realizado--bandejas-asignación-e-inicio-de-atención) contiene endpoints, permisos, archivos, evidencias y guía manual. **El usuario debe reiniciar voluntariamente el backend para cargar los cambios y registrar de nuevo el caso H2. Detenido antes de resoluciones/emisión externa.**

- **Ajuste del incremento 3 — director registra y asigna:** tras aceptar el recorrido anterior, el usuario pidió integrar recepción en `director-demo`. Concesión H2 explícita de `REGISTER_EXTERNAL_CASE` para 7602 con rol `DIRECTOR_INVESTIGACION`, sin añadirle `DEMO_RECEPCION`. Menú agrupado con **Registrar caso externo** y **Casos externos**, reutilizando formulario/servicios/endpoints sin cambios. Recibo/replay mantienen actor + UUID; recepción alternativa y separación de analistas conservadas. **72 pruebas backend aprobadas**, 15 casos Angular satisfactorios con cierre asistido de Karma y build correcto. Guía, archivos y evidencias en [§11.1 del plan](../../plan_flujo_externo_h2.md#111-ajuste-aceptado-de-alcance-registro-y-asignación-desde-el-director). Sin reinicios del usuario, Oracle, cambios del fixture/PDF o avance al incremento 4.

- **Retiro de `recepcion-demo`:** tras confirmar el ajuste anterior, el usuario solicitó dejar al director como único actor de registro. Retirados el alias backend, su correspondencia de capacidades, el selector de login y el menú independiente. Sin eliminar datos históricos ni cambiar formulario, servicios, fixture, tabla de recibos o PDF. **68 pruebas backend aprobadas**, 17 casos Angular satisfactorios con cierre asistido de Karma. Sin reinicios del usuario ni avance al incremento 4. Detalle y archivos en [§11.2 del plan](../../plan_flujo_externo_h2.md#112-retiro-simple-de-recepcion-demo).

- **Flujo externo H2 — incremento 4 completado, pendiente comprobación manual:** analista asignado resuelve individualmente solicitudes del caso EN_REVISION: EMITIR → APROBADA/EMITIDA transaccional con un certificado; OBSERVAR → OBSERVADA y NO_EMITIR → DENEGADA con motivo obligatorio. Historial append-only, replay exacto sin duplicados, conflictos, concurrencia y rollback probados. PDF bajo demanda con v4 sin cambios, datos del exdocente y sin firma oficial; fallo de descarga no altera la emisión. Director conserva registro/asignación/consulta, sin facultades de resolución o descarga; `recepcion-demo` continúa retirado. Caso permanece EN_REVISION y la observada espera incremento 5. **104 pruebas backend aprobadas**, 57 casos Angular satisfactorios con cierre asistido de Karma y build correcto. Sin Oracle/Docker, tablas nuevas, cambios del fixture/PDF interno ni reinicios del usuario. Endpoints, archivos, evidencias y guía en [§12 del plan externo](../../plan_flujo_externo_h2.md#12-incremento-4-realizado--resolución-individual-historial-y-pdf-externo-sintético). **Detenido antes de aclaraciones, segundas revisiones y cierre.**

- **Flujo externo H2 — incremento 5 completado, pendiente comprobación manual:** el usuario aprobó el incremento 4. Director registra aclaración con capacidad específica; anexa información a observación V2 sin sobrescribir/truncar y vincula un recibo técnico exclusivamente H2 a la revisión OBSERVAR. Solicitud vuelve a EN_REVISION; segunda decisión con control de versión reutiliza emisión/PDF y conserva ambas revisiones. Analista asignado cierra explícitamente solo con solicitudes terminales, certificados/relaciones coherentes y sin pendientes. Cierre idempotente con fecha backend; consultas, historiales y ambos PDF siguen disponibles tras CERRADO. Resultado probado: **3 solicitudes, 4 revisiones, 2 certificados**. **148 pruebas backend aprobadas**, 79 casos Angular satisfactorios con cierre asistido de Karma y build correcto. Sin restaurar `recepcion-demo`, tocar Oracle/PDF v4/flujo interno ni reiniciar servicios del usuario. Representación, límites de trazabilidad, archivos, evidencias y guía en [§13 del plan](../../plan_flujo_externo_h2.md#13-incremento-5-realizado--aclaración-segunda-revisión-y-cierre). **Detenido antes de Oracle e integración institucional.**

### Pendientes funcionales después del cierre E

- **Consulta:** fichas 21/3, catálogo `issuedOnly=true`, paginación/totales, corrección del diálogo y recarga acreditados contra SIGI4C en la nueva lectura ya cerrada. No queda pendiente repetir ese recorrido ni E; cualquier acceso Oracle adicional requiere autorización nueva.
- **Emisión institucional:** no hay flujo funcional de emisión V2 institucional. Existe únicamente el mecanismo transaccional de simulación H2 descrito arriba. Faltan criterios/contratos institucionales; no se deducen del estado de un proyecto ni se concede emisión por el rol del cliente. El CRUD de `template-demo` no es una implementación de ese flujo.
- **PDF institucional:** el flujo técnico ya funciona en el laboratorio sintético, pero su habilitación real sigue bloqueada. El contrato histórico está definido con procedencia y ausencias; solo el ensamblado estructural en memoria está implementado. Faltan aprobar texto/campos, plantilla/activos versionados, privacidad/permisos y evidencia histórica suficiente. La vista RO no expone el firmante; no se amplió ni se creó lector Oracle. La referencia de firma no prueba por sí sola inmutabilidad del contenido de su fila o de PERSONA. No usar datos actuales como equivalente del original. Opciones para futuros/históricos y seis decisiones priorizadas en la sección 19. Sin migraciones ni cambios de esquema/grants. **Único siguiente paso:** validar ese paquete con el tutor; cualquier lectura Oracle posterior requiere aprobación independiente.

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

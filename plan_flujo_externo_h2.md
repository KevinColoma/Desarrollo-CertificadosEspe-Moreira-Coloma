# SIGI Certificados — análisis y plan del flujo externo H2

**Fecha inicial:** 2026-12-06. **Actualización:** 2026-12-07. **Estado:** incrementos 1–4 aceptados por el usuario; retiro de `recepcion-demo` conservado. Incremento 5 implementado y probado exclusivamente en H2 (§13), pendiente de comprobación manual. No se autoriza Oracle ni integración institucional. Los apartados anteriores conservan la evolución histórica.

**Conclusión:** V2 ya representa **un caso → varias solicitudes → varias revisiones por solicitud → cero o un certificado por solicitud**. Falta implementar su gestión administrativa y su autorización, no crear otro sistema de certificados. El solicitante externo envía correo y **no inicia sesión**.

## 1. Estado actual comprobado

Rutas Java siguientes relativas a `backend/src/main/java/ec/edu/espe/sigi/certificates/`; rutas Angular relativas a `frontend/src/app/modules/certificados/`.

| Área | Implementación real y evidencia |
|---|---|
| Modelo institucional | [modelo_v2.dbml](docs/tesis/modelo_v2.dbml), tablas `caso_administrativo`, `solicitud_certificado`, `revision_administrativa`, `certificado`, `persona`, `rol`, `persona_rol` y las de investigación. Contraste físico **documental**, sin conexión, con [esquema_oracle_v2.sql](database/referencia/esquema_oracle_v2.sql) y [migracion_v2.sql](database/referencia/migracion_v2.sql). |
| Entidades Java | `core/model/identity/{Person,Role,PersonRole}.java` y `core/model/research/` mapean identidad, participación, funciones, proyecto, actividad, vínculos y cuatro subtipos. **No hay entidades JPA V2 de caso, revisión, solicitud o certificado**: las solicitudes/certificados actuales se consultan mediante proyecciones JDBC/SQL. |
| Certificado antiguo de plantilla | `core/model/certificates/Certificate.java` mapea **`CERTIFICADOS.CERTIFICATE`**, no `TESIS_ESPE.CERTIFICADO`. Su CRUD tiene perfil `template-demo`; no es el servicio de emisión V2 ni base para el flujo externo. `config/IdentityPersistenceConfig.java` delimita el escaneo JPA de identidad/investigación. |
| API funcional | `core/controller/research/ParticipationController.java`: GET listado/detalle propio. `core/controller/requests/InternalRequestQueryController.java`: GET seguimiento/detalle propio, incluido `issuedOnly`. Base `/api/v1.0/private/me/participations` y `/api/v1.0/private/me/certificate-requests`. POST de registro mediante ensamblajes explícitos; PDF mediante `CertificateTechnicalPdfController.java`, solo demostración sintética. **No existen endpoints de recepción, asignación, revisión, aclaración o cierre de casos.** |
| Seguimiento | `core/service/requests/InternalRequestQueryService.java` y `core/repository/requests/InternalRequestQueryRepository.java` limitan por titular y **`id_caso IS NULL`**. El DTO `InternalRequestResponseDTO` contiene estado y certificado opcional, **no historial de revisiones**. |
| H2, tras incremento 1 | [sigi4c-http-fixture.sql](backend/src/test/resources/requests/sigi4c-http-fixture.sql): casos/revisiones y FK compuesta de titularidad; siete estados de solicitud. 9103 conserva persona/participación/estado y referencia ahora al caso 9601 existente. Nuevos actores y tres participaciones externas libres. Sin operaciones administrativas ni firmantes. |
| Angular | `certificados-routing.module.ts` solo monta `PortfolioEntryComponent`; no hay bandeja administrativa. Existen portafolio, detalle de participación, lista/detalle de solicitudes y `TechnicalPdfPreviewComponent`. `frontend/src/app/layout/app.menu.component.ts` ofrece el portafolio según permiso, no una administración operativa. |
| PDF | `core/service/certificates/{CertificateTechnicalPdfService,CertificatePreviewRenderer,CertificatePdfGenerator,CertificatePreviewAssets}.java`, metadata/mapper/contexto existentes y [research-demo-v4.html](backend/src/main/resources/certificates/preview/research-demo-v4.html). Generación/descarga técnica funcional, no emisión institucional. |

**Antecedentes:** [estado_actual.md](docs/tesis/estado_actual.md) distingue ensayos SQL de funcionalidades Spring/Angular. Los [ensayos 14](database/referencia/ensayos/14_ensayo_flujo_externo_v2.sql) y [17](database/referencia/ensayos/17_resolver_observacion_y_cerrar_caso_v2.sql), con preparación/verificación 13–18, describen las tres decisiones y la segunda revisión. **Solo se leyeron; no ejecutarlos ni reutilizar sus datos históricos.** Sus criterios de proyecto y coincidencia asignador/firmante no son políticas generales.

El [contexto histórico](docs/tesis/contexto_historico.md) todavía menciona 16 tablas/PostgreSQL; prevalece V2 de 17 tablas/Oracle. El [plan arquitectónico anterior](docs/tesis/analisis_arquitectura_y_plan.md) propone casos/revisiones, pero su diagnóstico de cabeceras mock y usuario ADMIN por defecto está superado por la seguridad actual. Asimismo, `convenciones.md` no autoriza renombrar el esquema vigente a `CERTIFICADOS`.

## 2. Actores y permisos: existente frente a propuesta

**Existente:** `security/MockIdentityService.java` resuelve alias mediante un lector de personas/roles; `MockAuthFilter.java` revalida la sesión. `MockSecurityConfig.java` aplica CSRF y denegación por defecto. `core/model/identity/IdentityPermission.java` solo contiene:

`VIEW_OWN_CONTEXT`, `VIEW_OWN_PARTICIPATIONS`, `VIEW_OWN_INTERNAL_REQUESTS`, `CREATE_OWN_INTERNAL_REQUEST`.

Las tres últimas se conceden provisionalmente a `DOCENTE`; el alta depende del servicio habilitado. **El mock habitual sigue sin capacidades administrativas.** En H2, el incremento 1 añade la política explícita de §9. El cierre 2B documenta `ANALISTA`/`DIRECTOR_INVESTIGACION`, no acredita su provisión actual ni permisos de gestión.

En H2, `analista-paula` sí tiene el rol `ANALISTA`, sin permisos de gestión. `director-fernando` apunta a una persona con un rol deliberadamente llamado `CREATE_OWN_INTERNAL_REQUEST`, **no a un director autorizado**. Las etiquetas de [mock-identities.demo.ts](frontend/src/app/core/auth/mock-identities.demo.ts) no conceden autoridades.

| Actor/función | Alcance de diseño; capacidades técnicas H2 concretadas en §9, sin operaciones todavía |
|---|---|
| Solicitante externo | Persona registrada, sin alias/login ni rol autenticado `EXTERNAL_REQUESTER`. No necesita rol docente para que exista su participación. No inferir empleo o pérdida de acceso desde `PERSONA`, que no tiene estado laboral. |
| Recepción | Capacidad tentativa `REGISTER_EXTERNAL_CASE`: localizar al solicitante y consultar las participaciones necesarias con alcance restringido, registrar correo/caso y solicitudes. **La responsabilidad institucional está pendiente**; usar después una identidad administrativa sintética expresamente acordada, sin inventar un rol institucional de recepción. |
| Director administrativo | Capacidades tentativas de consultar seguimiento y `ASSIGN_EXTERNAL_CASE`. La selección del analista es un dato de destino validado en servidor; el asignador se obtiene de la sesión. Sin aprobación posterior obligatoria ni descarga de terceros concedida por defecto. |
| Analista | Capacidades tentativas de consultar/revisar sus casos y descargar sus certificados autorizados. Filtro obligatorio `caso.id_analista = actor autenticado`, también en totales, detalle, historial, participación y PDF. No aceptar el actor desde Angular. |

Los nombres finales y el alcance de cierre/recepción requieren acuerdo. Asociaciones temporales **en backend y solo H2 demo**, no en hosts normales/WSO2. El **director administrativo** asigna; `director_firmante` conserva una versión de autoridad/firma. Ninguno concede automáticamente las funciones del otro.

## 3. Modelo, estados y carencias concretas

- **Caso:** solicitante, analista/asignador opcionales, asunto/observación y fechas de recepción, asignación, inicio de atención y cierre. Estados: `RECIBIDO`, `ASIGNADO`, `EN_REVISION`, `CERRADO`.
- **Solicitud:** persona, participación, caso opcional, fecha, estado y observación. Interna con caso nulo; externa con caso informado. Estados: `REGISTRADA`, `EN_REVISION`, `OBSERVADA`, `APROBADA`, `DENEGADA`, `EMITIDA`, `CERRADA_SIN_EMISION`.
- **Revisión:** cada fila registra solicitud, analista, fecha, resolución y motivo. Resoluciones: **`EMITIR`, `OBSERVAR`, `NO_EMITIR`**; esta última produce `DENEGADA`, no un estado llamado `NO_EMITIR`.
- **Certificado:** único por solicitud, identificador único, fecha y FK de firmante en V2. Las FK compuestas de solicitud comprueban la misma persona en caso y participación. `UNIQUE(persona, participación)` aplica **entre todas las vías/casos**, incluso si una solicitud previa fue denegada.
- Los CHECK documentados enumeran valores: **no implementan por sí solos transiciones, autorizaciones, coherencia de fechas o cierre sin pendientes**. Una FK a persona tampoco acredita rol o asignación.

**Carencias:** V2 no conserva correo/adjuntos, clave única del mensaje, historial de asignaciones, creador del caso ni eventos separados de aclaración. `observacion` es acotado y mutable, no una bitácora. Para la demo: referencia/resumen de correo/aclaración allí y su referencia en el **nuevo motivo de revisión**. No equivale a custodiar originales o historial completo de aclaraciones; acordar soporte independiente si se exige, sin inventar resoluciones.

## 4. Demostración A–E propuesta

Usar **una persona externa sintética sin login y tres participaciones nuevas**, sin solicitudes previas; mantener intactos 8104/8105 y los históricos. No fijar ahora IDs ni alterar datos para simular antigüedad.

| Paso | Resultado visible y persistido propuesto |
|---|---|
| A. Recepción | Registrar un correo controlado, su fecha de recepción, referencia y asunto; crear **C1 con S1, S2 y S3** de la misma persona, todas REGISTRADA. Alta del lote atómica: un conflicto revierte caso y tres altas, sin caso huérfano. Si no se identifica persona/participación, detener; no fabricarlas a partir del correo. |
| B. Asignación | Director autorizado selecciona un analista habilitado. Caso RECIBIDO → ASIGNADO, con asignador de sesión y fecha backend. Segundo analista no obtiene acceso por cambiar parámetros. Reasignación fuera del primer recorrido. |
| C. Atención/revisión | Analista inicia caso EN_REVISION, fijando inicio una sola vez. Cada solicitud inicia su revisión independientemente. S1: EMITIR → APROBADA → EMITIDA + certificado; S2: OBSERVAR → OBSERVADA + motivo; S3: NO_EMITIR → DENEGADA + motivo, sin certificado. Caso sigue abierto. |
| D. Aclaración | Registrar referencia/resumen de aclaración de S2 mediante la función autorizada que se acuerde; retomar OBSERVADA → EN_REVISION. Añadir **segunda revisión**, por ejemplo EMITIR → APROBADA → EMITIDA. Conservar intacta la revisión OBSERVAR y su motivo. |
| E. Cierre | Acción explícita con permiso de cierre acordado: EN_REVISION → CERRADO solo con solicitudes terminales y consistentes. Resultado: un caso, tres solicitudes, **cuatro revisiones y dos certificados**. |

Este grafo es una **propuesta de servicio basada en los ensayos**, no una máquina de estados ya implementada. `APROBADA` es un paso interno de la transacción favorable del analista, **no aprobación del director**. OBSERVAR puede repetirse mediante nuevas revisiones. EMITIDA/DENEGADA son terminales en esta primera demo; reapertura de denegaciones y acción `CERRADA_SIN_EMISION` quedan fuera hasta definir política. Ese último estado existe en V2 y debe reconocerse coherentemente al consultar históricos.

Recepción: fecha del correo validada por el operador. Las demás fechas: backend, con orden temporal válido. Medir recepción→asignación, asignación→inicio e inicio→cierre, sin SLA inventado. Este último incluye esperas por aclaraciones, **no horas efectivas trabajadas**.

## 5. Reutilización sin debilitar el flujo interno

| Pieza | Reutilización y adaptación mínima necesaria |
|---|---|
| Solicitudes/participaciones | Mantener las mismas tablas/conceptos, proyecciones de investigación, DTO de detalle y mappers. Añadir consultas administrativas autorizadas; no quitar `id_caso IS NULL` ni sustituir el titular por el analista en las consultas `/me`. |
| Registro/emisión H2 | Compartir patrón transaccional y persistencia donde sea posible. `Sigi4cSyntheticIssuanceService`/repositorio están ligados al alta interna: **no aplicar su política 8104 al externo** ni crear otra tabla de certificados. Adaptación mínima sin cambiar el comportamiento interno. |
| PDF | Tras autorizar caso/solicitud, obtener el destinatario **del expediente**, no el nombre del analista. Reutilizar `CertificateDocumentMetadata`, mapper compatible, `CertificatePreviewContext`, renderer/generador/activos y `research-demo-v4` sin cambiar la plantilla. Añadir adaptador administrativo de consulta/descarga, no otro motor. |
| Límites PDF actuales | `CertificateTechnicalPdfService` llama seguimiento/portafolio propios; no sirve directamente para terceros. `CertificateHistoricalReadAssembler` también rechaza `caseId != null` y exige firmante: **no es un ensamblador externo disponible**. H2 seguirá usando certificados sintéticos sin firma, no un firmante/BLOB inventado para aparentar conformidad con V2 institucional. |
| Angular | Reutilizar estilos/fichas/metadatos. `ParticipationDetailComponent`, `InternalRequestDetailComponent` y `TechnicalPdfPreviewComponent` cargan rutas/permisos propios: separar mínimamente presentación/carga y aportar cliente administrativo tipado. Conservar cancelación y validación Blob; no conceder `VIEW_OWN_*` al analista como atajo. |
| Host | Extender el mismo `Sigi4cDemoHost`/`Sigi4cHttpStore`, sesión y CSRF, mediante ensamblaje H2 explícito; no un segundo login/backend. La nueva bandeja viviría en el módulo, siguiendo ADR-001, sin lógica de negocio en el layout. |

## 6. Controles mínimos del diseño

1. **Integridad:** validar caso→solicitud→participación→persona y permisos en cada comando/descarga. Actor autenticado y metadatos de emisión desde backend.
2. **Atomicidad:** alta del lote completa; asignación condicionada; resolución individual. EMITIR confirma revisión+certificado+estado juntos. Fallo técnico revierte esa resolución, preserva historia previa y otras solicitudes; nunca deniega automáticamente.
3. **Concurrencia:** bloqueo caso/solicitud en orden uniforme, revisión esperada y revalidación de asignación/estado; coordinar decisiones con cierre.
4. **Reintentos:** reconocer replay exacto sin nueva revisión/certificado; decisiones contradictorias/obsoletas dan conflicto. UNIQUE de certificado **no evita por sí solo revisiones duplicadas**. Probar doble clic y concurrencia.
5. **Correo:** acordar referencia y reconciliación del alta; asunto+persona no es clave única. V2 no identifica mensajes repetidos. Participaciones ya solicitadas bloquean otro lote, sin convertir la vía.
6. **Historia:** revisiones append-only, orden fecha/ID. Exigir motivo al observar/denegar en la demo por trazabilidad, no elegibilidad; sin truncamiento silencioso.
7. **Cierre:** caso no vacío, solicitudes terminales (`EMITIDA`, `DENEGADA`, `CERRADA_SIN_EMISION`), certificado solo para EMITIDA; cierre/fecha atómicos. La última no tendrá acción nueva en el MVP. Consulta/PDF autorizados continúan después del cierre, sin reemisión.

## 7. Plan de implementación pequeño, sujeto a autorización

Familia `/api/v1.0/private/administrative-cases`: implementadas bandeja, detalle, catálogo de analistas, asignación e inicio en §11. Las revisiones/descargas externas permanecen pendientes. Sin PATCH genérico de estado/analista.

| Incremento | Alcance | Aceptación focalizada futura |
|---|---|---|
| **1. Base H2 y autorización administrativa — completado** | Fixture ampliado, caso 9601 resuelto, identidades y capacidades técnicas según §9; sin entidades JPA nuevas ni operaciones administrativas. La deduplicación de correos y los comandos siguen pendientes. | Dos analistas, director y recepción distinguibles; negativa por defecto; internos 8104/8105 intactos. |
| **2. Recepción y consulta — completado** | Controller/service/repository JDBC/DTO y formulario Angular según §10. Correo manual, solicitante identificado y tres participaciones; detalle restringido al recibo del registro. | 1 caso/3 solicitudes; reintentos, mezcla de titulares y fallo intermedio probados sin altas parciales. Sin IMAP/SMTP/adjuntos. Pendiente comprobación manual. |
| **3. Asignación y atención — completado** | Bandejas y detalles acotados, catálogo de analistas habilitados, asignación e inicio transaccionales según §11. | Director consulta/asigna; analista asignado consulta/inicia; segundo analista aislado. Reintentos, concurrencia y recuperación por HTTP probados. Pendiente comprobación visual del usuario. |
| **4. Resolución por solicitud y PDF — completado** | Decisión manual individual, historial append-only, emisión transaccional H2 y descarga bajo demanda con v4 sin cambios, según §12. | 8301 EMITIDA/PDF; 8302 OBSERVADA; 8303 DENEGADA. Motivos, alcance, rollback y replay/concurrencia probados. Pendiente comprobación manual. |
| **5. Aclaración, segunda revisión y cierre — completado** | Director registra aclaración, analista realiza segunda decisión y cierra explícitamente; §13 documenta representación V2 y metadatos H2. | Caso con 3 solicitudes, 4 revisiones y 2 certificados; cierre bloqueado con pendientes y consultas/PDF disponibles después. Pendiente comprobación personal del usuario. |

Cada incremento debe cerrar con pruebas de servicio/HTTP y Angular **solo de su alcance**, sin repetir suites generales ni campañas Oracle. **Detenido al completar el incremento 5:** esperar comprobación personal; no avanzar a Oracle o integración institucional.

## 8. Preguntas concretas para el tutor

1. ¿Quién recibe/registra el correo y quién puede registrar aclaraciones y cerrar el caso? ¿Qué casos puede consultar cada función y quién puede descargar PDFs?
2. ¿Cómo se identifica/verifica al exdocente y se vincula el correo a una persona/participación? ¿Qué hacer si no existe en registros? No crear identidades automáticamente.
3. ¿Qué evidencia/referencia del correo y de cada aclaración debe conservarse? ¿Basta el resumen de la demo o hace falta registro independiente, autor y fecha de recepción? V2 no resuelve toda esa trazabilidad.
4. ¿Se permiten nuevas solicitudes en un caso ya asignado, reasignaciones, reapertura de denegadas o cierre sin emisión? ¿Cómo tratar otro correo sobre una participación ya solicitada, dada la unicidad global?
5. ¿Qué contenido, criterios de revisión y motivos deben aprobarse por categoría? No introducir reglas de liquidación, horas, empleo, antigüedad o indicadores.
6. ¿Qué definición de tiempos/esperas interesa medir y qué políticas de datos personales, entrega al correo y retención aplican? No hay envío de correo en el alcance inicial.
7. Para la futura etapa institucional: ¿quién autoriza el uso de firma, contenido y activos y cómo se preservará la fidelidad histórica? El director asignador no sustituye ese contrato.

**Trabajo realizado:** lectura offline y únicamente este documento nuevo. Sin modificar código, plantilla, fixtures, permisos o documentos previos; sin pruebas, SQL ejecutado, conexiones, Docker, reinicios o cambios Git destructivos. **Esperar revisión del plan antes de Build.**

## 9. Incremento 1 realizado — base H2 y capacidades provisionales

Actualización posterior al análisis, autorizada expresamente: **no se implementó recepción, asignación, revisión, aclaración, cierre ni emisión externa**.

### Datos preparados

- `CASO_ADMINISTRATIVO`: campos V2, cuatro estados, FK a solicitante/analista/asignador y UNIQUE `(id_caso,id_persona_solicitante)`. Se añadió únicamente el padre 9601 de la externa 9103 preexistente, sin cambiar esa solicitud.
- `SOLICITUD_CERTIFICADO`: observación opcional, siete estados V2, FK compuesta al caso/titular y participación/titular, unicidad global persona/participación y clave solicitud/persona.
- `REVISION_ADMINISTRATIVA`: identity, FK de solicitud/analista, fecha, motivo y resolución `EMITIR/OBSERVAR/NO_EMITIR`. Inicialmente vacía; no hay historial ni decisiones ficticias insertadas como si fueran actuaciones del sistema.
- Exdocente **7701**, sin roles ni alias/login, con participaciones **8301 (proyecto), 8302 (libro) y 8303 (publicación)**, todas sin solicitudes. Reutilizan investigación sintética; no se reutilizan 8104/8105 ni participaciones con solicitudes.
- Sin firmante/BLOB ni cambios de grants de las cuentas H2 existentes. Las nuevas tablas no conceden por sí mismas acceso a los usuarios RO/REG. Los CHECK validan dominios, no transiciones; las FK de actor validan existencia, no permisos o asignación. Esos controles de negocio quedan para los incrementos posteriores.

### Matriz explícita del laboratorio

| Alias / persona | Rol sintético exigido | Capacidades técnicas, sin endpoint operativo |
|---|---|---|
| `recepcion-demo` / 7601 | `DEMO_RECEPCION` | `REGISTER_EXTERNAL_CASE`, `REGISTER_EXTERNAL_CLARIFICATION` |
| `director-demo` / 7602 | `DIRECTOR_INVESTIGACION` | `VIEW_EXTERNAL_CASES`, `ASSIGN_EXTERNAL_CASE` |
| `analista-uno` / 7603 | `ANALISTA` | `VIEW_ASSIGNED_EXTERNAL_CASES`, `REVIEW_ASSIGNED_EXTERNAL_REQUEST`, `DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE`, `CLOSE_ASSIGNED_EXTERNAL_CASE` |
| `analista-dos` / 7604 | `ANALISTA` | Las mismas capacidades de ámbito asignado, como persona distinta |

Recepción/aclaración y cierre del analista son **asociaciones técnicas provisionales para preparar la demo**, no decisiones institucionales definitivas. `director-fernando`, `analista-paula` y `analista-marco` conservan sus roles/datos y **no reciben estas capacidades**. Ninguna identidad administrativa nueva recibe permisos propios de docente, ADMIN o comodines.

`Sigi4cDemoAdministrativePolicy` y su enum viven solo en `backend/src/test/java/.../config/sigi4c/`, sin escaneo automático. Exigen host demo explícito, `certificates.demo-administration.enabled=true`, perfiles exactos permitidos, modo local/loopback, Oracle deshabilitado, metadatos H2 y catálogo fijo. La concesión comprueba **alias + persona + rol revalidado en servidor**. El puerto opcional `security/MockPermissionExtension` tiene extensión vacía por defecto; el host habitual no registra esta política. Se conservan sesión, CSRF, denegación global y contratos HTTP. `/me` muestra las capacidades efectivas, sin campos nuevos; el selector Angular demo añade solo alias/etiquetas.

El guard `require(Permission)` valida capacidad del actor autenticado; **no valida asignación de casos todavía**, pues no hay servicios administrativos. Las pruebas HTTP verifican identidad/CSRF y que no aparecen controladores administrativos, no un flujo administrativo operativo. En rutas inexistentes, el rechazo global puede terminar en 401/403 por el despacho `/error` de Tomcat; no se modificó ese comportamiento.

### Pruebas y archivos

**60 pruebas backend focalizadas aprobadas**, Gradle nativo 0: 19 fixture, 12 política, 12 identidad HTTP, 1 extensión mock por defecto, 3 regresiones seleccionadas de sesión habitual, 8 emisión interna/transacciones/reintentos y 5 flujo HTTP/PDF interno. Incluyen rechazo de perfiles no permitidos y fuente no H2 mediante dobles, sin conexión Oracle. Primer intento: 57 casos, dos expectativas HTTP de 403 corregidas para distinguir la denegación global existente; evidencia conservada.

**2 aserciones Angular del selector aprobadas**, pero Karma requirió SIGTERM del grupo propio (`exit=-15`, cierre asistido), no salida nativa exitosa. Build `synthetic-pdf` correcto, con aviso CommonJS preexistente. Sin suites generales ni recorridos automatizados sobre la sesión del usuario.

Evidencias: `/tmp/opencode/sigi-external-base-verified-gbv_a4bj/` (backend final); `/tmp/opencode/sigi-external-base-tests-9_8ybeih/` (inicial); `/tmp/opencode/sigi-external-selector-8it94d26/` (Karma). Respaldo selectivo previo: `/tmp/opencode/sigi-external-base-t3mjwj5t/`.

Archivos de este incremento, además de este plan y `docs/tesis/estado_actual.md`:
- `backend/src/main/java/ec/edu/espe/sigi/certificates/security/{MockPermissionExtension,MockAuthFilter}.java`.
- `backend/src/main/java/ec/edu/espe/sigi/certificates/config/MockSecurityConfig.java`.
- `backend/src/test/resources/requests/sigi4c-http-fixture.sql`.
- `backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/{Sigi4cDemoHost,Sigi4cDemoAdministrativePolicy,Sigi4cAdministrativeFixtureTest,Sigi4cDemoAdministrativePolicyTest,Sigi4cAdministrativeIdentityHttpTest}.java`.
- `backend/src/test/java/ec/edu/espe/sigi/certificates/security/MockPermissionExtensionTest.java`.
- `frontend/src/app/core/auth/mock-identities.demo.{ts,spec.ts}`.

**Límite de entrega:** sin Oracle, Docker, cambios de SQL Oracle, JPA nuevo, controladores administrativos, plantilla/PDF alterados o cambios en la lógica interna. Cada nuevo arranque H2 carga el fixture ampliado; no se reiniciaron servicios del usuario. Queda preparada la base del **incremento 2**, pero su recepción/formulario/alta transaccional/deduplicación no se implementaron. Esperar nueva autorización.

## 10. Incremento 2 realizado — recepción manual y registro atómico

Implementado por autorización posterior al incremento 1. **Alcance cerrado aquí:** recepción puede identificar al exdocente 7701, seleccionar sus participaciones disponibles y registrar/confirmar un caso. No se implementaron asignación, atención, revisión, aprobación, denegación, aclaraciones, cierre, envío de correo ni emisión externa.

### Operaciones y permisos

Prefijo `/api/v1.0/private/reception`, ensamblado únicamente desde `Sigi4cDemoHost`:

| Operación | Contrato y alcance |
|---|---|
| `GET /applicant?identification=SYNTHETIC-EXT-1` | Busca por identificación exacta al solicitante permitido en este laboratorio (7701). Devuelve su nombre e identificación y solo participaciones sin solicitud previa: inicialmente 8301–8303. No hay búsqueda general ni creación de personas. |
| `POST /cases` | JSON: `personId`, `sender`, `subject`, `summary`, `receivedAt` con zona/offset y `participationIds`. Cabecera `Idempotency-Key`: UUID canónico. Devuelve 201 al crear, 200 en replay exacto y `Location` del detalle. |
| `GET /cases/{caseId}` | Exige la misma cabecera, el permiso vigente y la **misma persona registradora**, además del ID exacto asociado a esa clave. Un caso ajeno, el 9601 o una clave distinta devuelven 404 sin revelar su existencia. No hay listado de casos ni consulta por solicitante/asunto. |

Las tres operaciones exigen `REGISTER_EXTERNAL_CASE`, sin ampliar las capacidades del incremento 1. El filtro reconstruye identidad/roles desde la sesión y H2; el servicio vuelve a exigir la política administrativa. No acepta actor, roles, permisos, estados o IDs de caso/solicitud en el cuerpo. El `personId` es una selección que se comprueba contra el solicitante habilitado y cada participación; no acredita titularidad por venir del cliente. Respuestas nuevas con `Cache-Control: no-store`.

El controller tiene un perfil de escaneo no admitido por el host normal; solo se construye como bean explícito en la demo. Servicio y repositorio no tienen estereotipos de escaneo. La cadena mock habilita las rutas exactas únicamente si existe ese servicio; conserva la denegación global, la sesión y CSRF. En perfiles normales/WSO2 no se registra el conjunto. No se debilitó ningún servicio de consultas propias para reutilizarlo con recepción.

### Datos, atomicidad y reintentos

- Se reutilizan `CASO_ADMINISTRATIVO` y `SOLICITUD_CERTIFICADO` V2. Caso inicial **RECIBIDO**, tres solicitudes **REGISTRADA**, sin analista/asignador/revisiones/certificados.
- IDs generados por H2, no por Angular. `fecha_solicitud` procede del reloj backend. La fecha de recepción se introduce manualmente con offset, se valida como no futura y se guarda en hora de Sangolquí (`America/Guayaquil`). Correo válido, asunto/resumen no vacíos con límites V2; selección no vacía, sin repetidos, máximo 20.
- V2 no tiene remitente, clave de reintento ni creador. Se añadió **solo al fixture H2** `DEMO_RECEPCION_REGISTRO`: UUID único, persona registradora, huella SHA-256 del contenido, FK única al caso y remitente. No modifica Oracle/DBML ni pretende ser el diseño institucional definitivo de correspondencia.
- Una sola transacción JDBC, usando la misma fuente H2, bloquea al solicitante; revalida participaciones, crea caso, todas las solicitudes y su recibo técnico. Cualquier excepción revierte todo. Se mantienen las FK compuestas y la unicidad global persona/participación, incluso entre casos/vías.
- Mismo UUID + mismo contenido + misma identidad: devuelve el caso ya creado sin insertar. El orden de selección no cambia la huella. UUID reutilizado con otros datos/actor: 409. UUID nuevo con participaciones ya solicitadas: 409, sin caso vacío. Probadas carreras con la misma clave y con claves diferentes.
- **Asunto/persona/remitente no identifican de forma única un correo.** Pedidos diferentes con participaciones disjuntas pueden compartir asunto y persona. Esta estrategia evita repetir una entrega HTTP y respeta la unicidad de solicitudes; no demuestra que dos correos sean el mismo mensaje. No se capturan Message-ID real, adjuntos ni correo íntegro.
- La tabla técnica es un apoyo del laboratorio efímero; no hay scripts Oracle, migraciones, entidades JPA nuevas ni cambios de grants RO/REG. El adaptador utiliza la conexión propietaria de esta H2 de pruebas, nunca una cuenta Oracle.

### Pantalla

Ruta **`/certificados/recepcion`**, menú **Certificados → Recepción externa**, visible por permiso backend, no por etiqueta de rol. Formulario de remitente, fecha/hora, asunto y resumen; consulta por identificación; selección de participaciones; confirmación con caso/solicitudes/estados y botón **Actualizar detalle**.

Se conserva el diseño de tarjetas, colores de tema y el distintivo discreto existente. Sin banners técnicos adicionales ni opción de iniciar sesión como exdocente.

Mientras el alta está pendiente se bloquean campos/envíos. Ante una respuesta incierta, **Reintentar el mismo registro** conserva cuerpo y UUID. Un rechazo definitivo permite corregir/actualizar. Cambiar de identidad o perder el permiso cancela observaciones HTTP y limpia datos mostrados; no puede deshacer una transacción que el servidor ya hubiera confirmado.

La clave y los datos quedan **solo en memoria de la pantalla**, no en URL ni almacenamiento del navegador. **Recargar/navegar fuera pierde la confirmación y su acceso desde esta UI**; no se abre por ello una consulta general. Si el servidor ya confirmó, las participaciones dejan de estar disponibles. H2 conserva datos mientras vive ese proceso y los pierde al reiniciarlo. Una recuperación duradera de correspondencia requerirá un diseño posterior autorizado.

### Validación realmente ejecutada

**81 pruebas backend focalizadas aprobadas, Gradle nativo 0**, ninguna omitida:

| Grupo | Casos |
|---|---:|
| Servicio de recepción: registro, fecha backend, titularidad, validaciones, replay, conflictos, rollback intermedio/final, alcance de confirmación y dos carreras concurrentes | 12 |
| HTTP real H2: identidad, tres solicitudes, consulta con clave, denegación a cinco actores, sesión/CSRF, rechazo de campos administrativos, datos inválidos y revocación de rol | 8 |
| Aislamiento de escaneo mock/WSO2 (sin iniciar WSO2 ni fuentes reales) | 2 |
| Mock habitual: ausencia del servicio/rutas de recepción y dos regresiones seleccionadas de sesión/CSRF, con fuente simulada | 3 |
| Fixture y restricciones del incremento 1 | 19 |
| Política administrativa e identidad HTTP del incremento 1 | 24 |
| Emisión interna, rollback/reintentos/concurrencia y HTTP/PDF 8104/8105 | 13 |

**12 casos Angular con aserciones satisfactorias:** nueve de pantalla y tres del cliente HTTP (selección/confirmación, doble envío, reintento, conflicto, consulta limitada, cambio de sesión, denegación y WSO2). Karma necesitó cierre asistido del grupo de procesos propio (`exit=-15`), por lo que **no se afirma salida nativa exitosa**. Build `synthetic-pdf` correcto; único aviso final: CommonJS preexistente de `fast-sha256`. Revisión visual y prueba manual del usuario pendientes.

Evidencias finales:
- Backend y comando exacto: `/tmp/opencode/sigi-reception-verified-dvo7gamp/`.
- Angular y comando exacto: `/tmp/opencode/sigi-reception-angular-final-8htbt79s/`.
- Build: `/tmp/opencode/sigi-reception-frontend-build/`.
- Respaldo selectivo anterior: `/tmp/opencode/sigi-reception-before-2zo2utc3/`.

### Archivos del incremento

Rutas Java relativas a `backend/src/main/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `core/controller/reception/ReceptionController.java`, `core/service/reception/ReceptionService.java`, `core/repository/reception/{ReceptionRepository,JdbcReceptionRepository}.java`, `core/dto/reception/ReceptionDTO.java`.
- Ajustado: `config/MockSecurityConfig.java`.

Pruebas/ensamblaje, relativos a `backend/src/test/`:
- `resources/requests/sigi4c-http-fixture.sql`.
- `java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoHost.java`.
- Nuevos: `java/ec/edu/espe/sigi/certificates/config/sigi4c/{Sigi4cReceptionServiceTest,Sigi4cReceptionHttpTest,ReceptionProfileIsolationTest}.java`.
- Ajustados: `java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cAdministrativeIdentityHttpTest.java` (nombre/alcance de comprobación de operaciones aún ausentes) y `java/ec/edu/espe/sigi/certificates/security/MockSessionSecurityTest.java` (prueba focalizada de aislamiento).

Angular, relativos a `frontend/src/app/`:
- Nuevos: `modules/certificados/interfaces/reception.interface.ts`, `modules/certificados/services/reception.service.ts`, `modules/certificados/services/reception.service.spec.ts` y `modules/certificados/pages/reception/reception.component.{ts,html,scss,spec.ts}`.
- Ajustados: `core/auth/auth.types.ts`, `layout/app.menu.component.ts`, `modules/certificados/certificados.module.ts`, `modules/certificados/certificados-routing.module.ts`.
- Documentación: este plan y `docs/tesis/estado_actual.md`.

### Arranque y comprobación manual exactos

**No se cerraron ni reiniciaron servicios del usuario.** Si ya tienes procesos ocupando 18086/14206, no lances una segunda copia; decide tú cuándo detenerlos/actualizarlos. Reiniciar el backend elimina las altas de esa sesión H2.

**Terminal 1 — backend H2 con PDF existente:**

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/backend
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 bash ./gradlew --offline --no-daemon syntheticPdfDemo
```

**Terminal 2 — Angular y proxy local:**

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/frontend
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

No uses `bootRun`, un perfil Oracle ni tareas operativas para esta prueba.

1. Abre **http://127.0.0.1:14206/login**. Si había otra sesión, ciérrala desde la aplicación.
2. Selecciona **Recepción — H2 sintético** (`recepcion-demo`) e inicia sesión.
3. En el menú abre **Certificados → Recepción externa**, o ve a **http://127.0.0.1:14206/certificados/recepcion**.
4. Completa: remitente **`exdocente@example.test`**, fecha/hora **01/01/2026 09:00** (hora local del equipo, no futura), asunto **Solicitud de tres certificados**, resumen **Solicito certificados de mis participaciones en proyecto, libro y publicación**.
5. En Identificación deja **`SYNTHETIC-EXT-1`** y pulsa **Consultar solicitante**. Debe aparecer **Exdocente Demo · 7701**, con 8301, 8302 y 8303 disponibles.
6. Marca las tres y pulsa **Registrar caso** una sola vez. Debes ver **un caso RECIBIDO** y **tres solicitudes REGISTRADA**, una por participación. Los IDs son generados por el backend; no se requiere un número fijo.
7. Pulsa **Actualizar detalle**: debe conservar el mismo caso y las tres solicitudes, sin generar filas nuevas. Si hubo un problema de red, utiliza **Reintentar el mismo registro**, sin recargar la página.
8. Opcional: pulsa **Nuevo registro** y vuelve a consultar 7701. Las tres participaciones ya solicitadas no deben aparecer como disponibles. Un registro nuevo de esas mismas participaciones no está permitido.
9. Para la regresión interna manual, cierra sesión, entra como `docente-carlos` y verifica 8104 (emisión/PDF) y 8105 (REGISTRADA sin certificado). No son las participaciones del caso externo.

**Cierre original del incremento 2:** se detuvo para comprobación personal. Posteriormente el usuario confirmó el registro correcto y autorizó el incremento 3, documentado en §11.

## 11. Incremento 3 realizado — bandejas, asignación e inicio de atención

**Autorización y alcance:** el usuario aceptó el incremento 2 y confirmó personalmente el registro correcto del caso de 7701 con tres participaciones. Se implementó exclusivamente el siguiente recorrido: **recepción registra → director consulta/asigna → analista asignado consulta/inicia atención**. La comprobación visual de este nuevo incremento corresponde al usuario; las evidencias siguientes son automatizadas, no una validación manual de interfaz.

### Endpoints y capacidades

Base **`/api/v1.0/private/administrative-cases`**, disponible únicamente por ensamblaje explícito del host H2.

| Método/ruta relativa | Permiso y alcance | Resultado |
|---|---|---|
| `GET ?page=0&size=20` | `VIEW_EXTERNAL_CASES`: director; `VIEW_ASSIGNED_EXTERNAL_CASES`: solo `id_analista=persona autenticada` | Página tipada con `content`, `totalElements`, `page`, `size`. Tamaño 1–100 y orden recepción/ID descendente. Mismo filtro para filas y conteo; no admite un `analystId` del cliente para cambiar el alcance. |
| `GET /{caseId}` | Mismos permisos, con el mismo alcance por caso | Cabecera/fechas/responsables, resumen y solicitudes; cada participación incluye ID, categoría, título, fechas propias y funciones disponibles. No devuelve remitente, clave/huella del recibo, firma o PDF. |
| `GET /analysts` | `ASSIGN_EXTERNAL_CASE` | Solo analistas del catálogo H2 cerrado, actualmente 7603/7604, con identidad/rol/capacidades vigentes. |
| `POST /{caseId}/assignment` | `ASSIGN_EXTERNAL_CASE` | Cuerpo exacto `{"analystId":7603}`. Asignador obtenido de la sesión; no se admiten estados, fechas o responsables adicionales. |
| `POST /{caseId}/start-attention` | `START_ASSIGNED_EXTERNAL_CASE` y coincidencia de `id_analista` | Cuerpo exacto `{}`. Inicio de atención sin parámetros administrativos del cliente. |

GET y comandos devuelven `Cache-Control: no-store`; comandos con sesión y CSRF, respuesta 200 tanto al confirmar como al repetir exactamente. Caso inexistente o ajeno al analista: **404**. Actor sin capacidad: **403** (sin sesión: 401 en las consultas); entrada inválida: **400**; estado/asignación incompatible: **409**.

La ruta literal `/analysts` se autoriza antes de la variable `/{caseId}`. No hay alta genérica, PATCH, reasignación, revisiones, descarga externa o cierre.

### Separación de responsabilidades y datos

- **Director 7602:** conserva `VIEW_EXTERNAL_CASES` y `ASSIGN_EXTERNAL_CASE`. Ve los casos de la H2 (incluido el 9601 sintético preexistente), sus solicitudes y los casos ya en atención; no puede iniciar atención como si fuera el analista.
- **Analistas 7603 y 7604:** mantienen el alcance `VIEW_ASSIGNED_EXTERNAL_CASES` y reciben únicamente la nueva capacidad **`START_ASSIGNED_EXTERNAL_CASE`**. Se separó de lectura y de `REVIEW_ASSIGNED_EXTERNAL_REQUEST`: consultar no debe autorizar una mutación y empezar atención no es una resolución. Los permisos provisionales de incrementos anteriores no abren endpoints de resolución/PDF/cierre.
- **Recepción:** mantiene exactamente sus operaciones y confirmación restringida del incremento 2; no obtiene acceso a estas bandejas. El director no usa el UUID del recibo para consultar: es un contrato administrativo independiente.
- Las capacidades siguen dependiendo de la política explícita H2 (alias + persona + rol esperado y autoridades efectivas), no de etiquetas Angular, ADMIN, comodines o `DIRECTOR_FIRMANTE`. Ni `analista-paula` ni `director-fernando` reciben acceso por su nombre/rol.
- `AdministrativeCaseAccess` es el puerto del módulo; `Sigi4cAdministrativeCaseAccess` adapta la política/identidades solo en pruebas/host H2. No hay entidades JPA nuevas, beans administrativos escaneables en perfiles normales ni modificaciones WSO2.
- El repositorio aplica `(? OR c.id_analista=?)` con valores derivados del backend en **listado, conteo, cabecera, resumen, solicitudes, funciones de participación y bloqueo para comandos**. No basta con que el actor sea ANALISTA. Las solicitudes/participaciones se unen también por titularidad V2.
- Las solicitudes y participaciones se consultan dentro del detalle autorizado, sin endpoints independientes que permitan eludir ese alcance. No se modificaron consultas propias `VIEW_OWN_*`, el filtro interno `id_caso IS NULL` ni su emisión automática.

### Transacciones, transiciones y fechas

Sin tablas nuevas, migraciones o cambios del fixture en este incremento:

1. **`RECIBIDO → ASIGNADO`**: bloqueo `FOR UPDATE` del caso y actualización condicionada; guarda `id_analista`, `id_asignador` autenticado y `fecha_asignacion` del reloj backend. Exige campos de asignación/inicio todavía vacíos.
2. **`ASIGNADO → EN_REVISION`**: bloqueo del caso dentro del alcance del analista, comprobación de asignación y actualización condicionada; guarda `fecha_inicio_atencion` del reloj backend.
3. Se conserva `fecha_recepcion` y no se cambian el estado/fecha de las solicitudes: **las tres siguen REGISTRADA**. No se crean revisiones ni certificados.
4. Las fechas se generan y muestran en hora de Sangolquí. Las consultas no escriben. Las lecturas compuestas usan una transacción de solo lectura con snapshot repetible para mantener coherencia entre página/conteo o cabecera/solicitudes.
5. Misma asignación confirmada (mismo caso, analista y asignador) devuelve lo registrado sin cambiar la fecha, incluso si el caso ya inició atención. Inicio repetido por el mismo analista devuelve la misma fecha confirmada. No se requiere UUID adicional porque no hay reasignación/reapertura y el registro V2 conserva inequívocamente ambas operaciones.
6. Cambiar de analista o ejecutar un comando incompatible produce conflicto; no sobrescribe responsables/fechas. Dos asignaciones contradictorias concurrentes dejan solo una ganadora; las carreras de replay de asignación/inicio devuelven el mismo registro.
7. Cualquier error posterior a UPDATE revierte también el estado y sus fechas/responsables. Se probó expresamente el fallo intermedio de ambas operaciones.
8. El lector de identidad existente exige su propia frontera transaccional RO; **no se debilitó**. El catálogo se comprueba antes de la transacción de escritura y el rol ANALISTA del candidato ya aprobado por la política se vuelve a validar y bloquear con JDBC dentro de ella. Una selección que dejó de estar habilitada se rechaza. El replay exige que el actor y el candidato sigan autorizados.

### Interfaz y persistencia mientras vive H2

Mismo módulo/layout, sin segundo frontend ni navegación paralela:

- Menú por capacidades: director **Certificados → Casos externos**; analista **Certificados → Mis casos asignados**.
- Rutas Angular **`/certificados/casos`** y **`/certificados/casos/:caseId`**. Bandeja paginada, detalle con tres solicitudes, etiquetas de estado, selector autorizado y comandos explícitos según capacidad/estado.
- Tarjetas/variables de tema y tablas adaptables, indicador de carga y el único distintivo discreto de demostración existente.
- Doble envío bloqueado; ante respuesta incierta conserva el analista/acción del comando para reintentar exactamente. Un 409 indica actualizar el detalle. No hay botón de reasignación ni resoluciones.
- Cambiar sesión cancela suscripciones y limpia bandeja, detalle, catálogo, selección y comando pendiente. Las respuestas tardías del actor anterior no vuelven a mostrar sus datos.
- Bandeja y detalle se reconstruyen desde el backend después de recargar Angular. No requieren memoria del recibo, localStorage ni claves en URL. La ruta conserva solo el ID público del caso y el backend vuelve a validar su alcance.
- Esta persistencia dura **mientras continúe el mismo proceso H2**. No se implementó persistencia a disco ni recuperación de una sesión anterior del backend.

### Pruebas realmente ejecutadas

**102 pruebas backend focalizadas aprobadas**, cero fallos/omisiones, **Gradle nativo 0**:

| Grupo | Casos |
|---|---:|
| Nuevo servicio administrativo: consultas/solicitudes, alcance/conteos, fechas, roles, replay, conflictos, rollback de cada comando y tres carreras concurrentes | 13 |
| Nuevo HTTP real H2: recepción previa, director asigna, analista inicia, segundo analista aislado, actores sin permiso, validaciones/CSRF, catálogo vivo y nuevos clientes HTTP sin memoria del recibo | 8 |
| Recepción (servicio y HTTP), incluidas atomicidad/idempotencia originales | 20 |
| Aislamiento mock/WSO2 por escaneo y tres comprobaciones seleccionadas del mock habitual con fuente simulada | 5 |
| Fixture V2 y política/identidad administrativas actualizadas | 43 |
| Emisión interna/transacciones y recorrido HTTP/PDF 8104/8105 | 13 |

**31 casos Angular con aserciones satisfactorias:** 12 pantalla administrativa, 5 cliente HTTP administrativo, 2 menú y 12 regresiones de recepción. Incluyen reconstrucción del componente/ruta, alcance del cliente, cambio de sesión/respuestas tardías, doble envío y replay, conflicto, confirmación, CSRF y exclusión WSO2. **Karma requirió cierre asistido** del grupo de procesos de prueba propio (`exit=-15`): no se presenta como salida nativa exitosa.

Compilación `synthetic-pdf` correcta; permanece el aviso CommonJS preexistente de `fast-sha256`. La tarea de arranque Gradle se comprobó con `--dry-run`; el mismo host con `--synthetic-pdf` arrancó y atendió HTTP en puertos efímeros de las pruebas. **No se relanzaron servicios en los puertos del usuario ni se afirma una prueba manual/F5 real del navegador**: recuperación comprobada por recreación de Angular y nuevas consultas/clientes HTTP; comprobación visual pendiente.

Evidencias:
- Backend final, XML y comando: **`/tmp/opencode/sigi-assignment-verified-qwyjitsx/`**.
- Angular, log/comando/estado de cierre: **`/tmp/opencode/sigi-assignment-angular-mz8vkble/`**.
- Build: **`/tmp/opencode/sigi-assignment-frontend-build/`**.
- Respaldo selectivo previo: **`/tmp/opencode/sigi-assignment-before-8gsfpc7x/`**.

### Archivos del incremento

Java principal, relativos a `backend/src/main/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `core/dto/administration/AdministrativeCaseDTO.java`, `core/controller/administration/AdministrativeCaseController.java`, `core/service/administration/{AdministrativeCaseAccess,AdministrativeCaseService}.java`, `core/repository/administration/{AdministrativeCaseRepository,JdbcAdministrativeCaseRepository}.java`.
- Ajustado: `config/MockSecurityConfig.java` (rutas exactas habilitadas solo si existe el servicio).

Java de pruebas/host, relativos a `backend/src/test/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `config/sigi4c/{Sigi4cAdministrativeCaseAccess,Sigi4cAdministrativeCaseServiceTest,Sigi4cAdministrativeCaseHttpTest}.java`.
- Ajustados: `config/sigi4c/{Sigi4cDemoHost,Sigi4cDemoAdministrativePolicy,Sigi4cDemoAdministrativePolicyTest,Sigi4cAdministrativeIdentityHttpTest,ReceptionProfileIsolationTest}.java` y `security/MockSessionSecurityTest.java`.

Angular, relativos a `frontend/src/app/`:
- Nuevos: `modules/certificados/interfaces/administrative-case.interface.ts`, `modules/certificados/services/administrative-case.service.{ts,spec.ts}`, `modules/certificados/pages/administrative-cases/administrative-cases.component.{ts,html,scss,spec.ts}`, `layout/app.menu.component.spec.ts`.
- Ajustados: `core/auth/auth.types.ts`, `layout/app.menu.component.ts`, `modules/certificados/certificados.module.ts`, `modules/certificados/certificados-routing.module.ts`.
- Documentación: este plan y `docs/tesis/estado_actual.md`.

### Arranque y guía manual

Se detectaron servicios existentes en **18086** (backend) y **14206** (Angular). **No se cerraron ni reiniciaron.** El backend que ya estaba ejecutándose no carga estos nuevos beans automáticamente: **debes reiniciarlo tú cuando aceptes perder sus altas H2 y volver a registrar el escenario**. No lances una segunda copia sobre esos puertos. Si Angular sigue en modo `serve --configuration=synthetic-pdf`, su recarga de cambios no necesita un segundo proceso.

**Terminal backend, una vez que tú decidas detener la instancia anterior:**

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/backend
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 bash ./gradlew --offline --no-daemon syntheticPdfDemo
```

**Terminal Angular, únicamente si no está ya funcionando la instancia correcta:**

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/frontend
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

No usar `bootRun`, perfiles Oracle ni tareas operativas. Luego:

1. Abre **http://127.0.0.1:14206/login**. Cierra cualquier sesión previa desde la aplicación.
2. Entra como **Recepción — H2 sintético** (`recepcion-demo`). En **Recepción externa**, registra remitente `exdocente@example.test`, fecha pasada `01/01/2026 09:00`, asunto `Solicitud de tres certificados` y un resumen. Consulta **`SYNTHETIC-EXT-1`**, comprueba 7701 y selecciona **8301/8302/8303**. Registra el caso y anota su ID.
3. Cierra sesión y entra como **Director administrativo — H2 sintético** (`director-demo`).
4. Abre **Certificados → Casos externos** o **http://127.0.0.1:14206/certificados/casos**. Busca el caso del solicitante **Exdocente Demo · 7701** por su asunto/ID; el **9601** es una referencia sintética previa, no el nuevo caso de este recorrido.
5. Pulsa **Abrir**. Comprueba tres solicitudes REGISTRADA y las participaciones 8301–8303. Selecciona **Analista Uno** y pulsa **Asignar caso**.
6. Comprueba **ASIGNADO**, responsable Analista Uno, asignador **7602** y fecha de asignación. Pulsa **Actualizar** y recarga Angular: deben conservarse ID, responsable y fechas, sin ofrecer reasignación.
7. Cierra sesión y entra como **Analista Uno — H2 sintético** (`analista-uno`). Abre **Mis casos asignados**, entra al caso y comprueba sus tres solicitudes.
8. Pulsa **Iniciar atención**. Comprueba **EN_REVISION** y fecha de inicio; la recepción/asignación permanecen iguales. Las solicitudes siguen REGISTRADA y no se ofrece resolución o emisión.
9. Recarga Angular en **`/certificados/casos/{ID_ANOTADO}`** y luego consulta la bandeja: el caso/estado/fechas deben persistir mientras el backend siga activo.
10. Cierra sesión y entra como **Analista Dos — H2 sintético** (`analista-dos`). El caso del primero **no aparece ni cuenta en su bandeja**. Introduce su URL de detalle: debe mostrar un mensaje de caso no disponible, sin solicitudes/participaciones del otro analista ni acción de inicio.
11. Opcional: vuelve a `director-demo` y verifica EN_REVISION y las mismas fechas. Recepción conserva su alta restringida; `docente-carlos` conserva 8104 (emisión/PDF) y 8105 (REGISTRADA sin certificado).

**Entrega detenida al finalizar el incremento 3.** Sin Oracle, Docker, cambios de esquema/datos/cuentas Oracle, nuevas reglas institucionales, adjuntos, reasignación, resoluciones, aclaraciones, cierre o emisión externa. No se modificó `research-demo-v4`, el fixture ni la lógica interna. Esperar la comprobación personal del usuario y autorización independiente antes del incremento 4.

### 11.1. Ajuste aceptado de alcance: registro y asignación desde el director

Tras confirmar manualmente el recorrido del incremento 3, el usuario solicitó este ajuste pequeño; **no autoriza el incremento 4**.

- `director-demo` / **7602** recibe explícitamente **`REGISTER_EXTERNAL_CASE`** en `Sigi4cDemoAdministrativePolicy`, además de sus capacidades de consulta/asignación. Se siguen exigiendo alias, persona y rol backend **`DIRECTOR_INVESTIGACION`**; no se le asigna `DEMO_RECEPCION`, ni aclaraciones, ni capacidades de analista. Sin cambios fuera del host H2.
- Menú del director: un mismo grupo **Certificados** contiene **Registrar caso externo** (`/certificados/recepcion`) y **Casos externos** (`/certificados/casos`). Se reutilizan íntegramente formulario, servicio, DTO, repositorio y endpoints de recepción; el servicio ya aceptaba cualquier actor autorizado por la política.
- `recepcion-demo` sigue registrando como alternativa, sin bandeja/asignación. Los analistas continúan sin permiso de registro. No cambian asignación, inicio, estados/fechas, el exdocente sin login ni la lógica interna/PDF.
- `DEMO_RECEPCION_REGISTRO` conserva al actor real: al registrar el director guarda **7602**. Confirmación/replay siguen vinculados a identidad registradora + UUID + contenido/caso; **ni siquiera los dos actores autorizados pueden consultar el recibo o reutilizar el UUID del otro**. El director conserva su consulta administrativa independiente sin UUID.
- Sin tablas, roles, migraciones, DBML o endpoints nuevos; sin cambios en las transacciones, titularidad, restricciones de duplicados, CSRF o `research-demo-v4`.

**Validación focalizada:** **72 pruebas backend aprobadas, Gradle nativo 0**: 11 HTTP de recepción (incluido director registra → lista → asigna en la misma sesión → analista inicia), 12 del servicio de recepción, 8 HTTP administrativos, 24 de política/identidad, 4 de aislamiento/extensión mock habitual y 13 regresiones internas/PDF. Se parametrizaron registro/replay, CSRF/entradas y revocación de rol para recepción y director; se añadieron comprobaciones cruzadas de recibos. **15 casos Angular con aserciones satisfactorias** (3 menú y 12 recepción), con cierre asistido de Karma (`exit=-15`, no salida nativa exitosa). Build `synthetic-pdf` correcto, con aviso CommonJS preexistente. No se afirma revisión manual propia de interfaz.

Evidencias: `/tmp/opencode/sigi-director-reception-tests-56t2twnr/` (backend), `/tmp/opencode/sigi-director-reception-angular-7v73_o0c/` (Angular), `/tmp/opencode/sigi-director-reception-build/` (build); respaldo selectivo previo `/tmp/opencode/sigi-director-reception-before-arwhakno/`.

**Archivos modificados en este ajuste (9):**
- `backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoAdministrativePolicy.java`.
- En el mismo directorio: `Sigi4cDemoAdministrativePolicyTest.java`, `Sigi4cAdministrativeIdentityHttpTest.java`, `Sigi4cReceptionHttpTest.java` y `Sigi4cAdministrativeCaseHttpTest.java`.
- `frontend/src/app/layout/app.menu.component.ts` y `frontend/src/app/layout/app.menu.component.spec.ts`.
- Este plan y `docs/tesis/estado_actual.md`.

**Guía manual sin sesión de recepción:**
1. **No se cerraron/reiniciaron servicios.** Cuando decidas cargar la política nueva, reinicia tú el backend con el comando `syntheticPdfDemo` de §11; se reconstruye H2 y debes recrear el caso. No inicies una segunda copia. Angular en modo `serve` recarga el menú; vuelve a iniciar sesión para obtener las capacidades actualizadas.
2. En http://127.0.0.1:14206/login entra directamente como **Director administrativo — H2 sintético** (`director-demo`).
3. Abre **Certificados → Registrar caso externo**. Completa remitente `exdocente@example.test`, fecha pasada, asunto y resumen; consulta **`SYNTHETIC-EXT-1`**, selecciona **8301/8302/8303** y registra. Comprueba un caso RECIBIDO y tres solicitudes REGISTRADA.
4. **Sin cerrar sesión**, abre **Casos externos**, entra al nuevo caso de 7701, selecciona **Analista Uno** y pulsa **Asignar caso**. Debe quedar ASIGNADO con asignador 7602.
5. Ahora sí, cierra sesión y entra como `analista-uno`; en **Mis casos asignados** abre el caso y pulsa **Iniciar atención**. Debe quedar EN_REVISION y sus solicitudes seguir REGISTRADA.

**Detenido tras este ajuste al incremento 3. Sin resoluciones ni emisión externa.**

### 11.2. Retiro simple de `recepcion-demo`

Por petición del usuario, tras comprobar que el director ya registra y asigna:
- Retirados alias backend, correspondencia de capacidades y opción del selector de login. `recepcion-demo` ya no inicia sesión (401) ni obtiene capacidades, aunque existan sus datos antiguos.
- Eliminado únicamente el menú independiente de recepción. El director conserva **Registrar caso externo** y **Casos externos**; formulario, endpoints, idempotencia, transacciones, asignación e inicio no cambian.
- **No se borraron** persona 7601, rol sintético, casos/recibos históricos o la tabla `DEMO_RECEPCION_REGISTRO`. No tienen un acceso operativo asociado. Sin cambios de fixture, Oracle, plantilla/PDF o flujo interno.
- Actualizadas las pruebas para registrar con el director y comprobar expresamente el rechazo del alias retirado. **68 pruebas backend aprobadas** (Gradle nativo 0); **17 casos Angular con aserciones satisfactorias**, con cierre asistido de Karma (`exit=-15`, no éxito nativo).

Archivos modificados: `backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/{Sigi4cDemoHost,Sigi4cDemoAdministrativePolicy,Sigi4cDemoAdministrativePolicyTest,Sigi4cAdministrativeIdentityHttpTest,Sigi4cReceptionHttpTest,Sigi4cAdministrativeCaseHttpTest}.java`; `frontend/src/app/core/auth/mock-identities.demo.{ts,spec.ts}`; `frontend/src/app/layout/app.menu.component.{ts,spec.ts}`; este plan y `docs/tesis/estado_actual.md`.

Evidencias: `/tmp/opencode/sigi-remove-reception-tests-53yjf4zt/` y `/tmp/opencode/sigi-remove-reception-angular-ynu88wi_/`. Respaldo selectivo: `/tmp/opencode/sigi-remove-reception-before-1_dttldm/`.

No se reiniciaron servicios. Para cargar el catálogo backend actualizado, el usuario debe reiniciarlo cuando lo decida (reconstruye H2). El recorrido permanece **director → registrar → asignar → analista inicia**, según §11.1. Sin avance al incremento 4.

## 12. Incremento 4 realizado — resolución individual, historial y PDF externo sintético

Implementado tras autorización explícita del usuario, conservando la limpieza de §11.2: **no se restauró `recepcion-demo`**. El director sigue registrando/asignando y el analista asignado resuelve manualmente. No hay reglas institucionales automáticas ni segunda aprobación.

### Operaciones y permisos

Base: **`/api/v1.0/private/administrative-cases/{caseId}/requests/{requestId}`**.

| Método/ruta | Contrato | Autorización |
|---|---|---|
| `GET /reviews` | Historial tipado: IDs de caso/solicitud, estado, certificado opcional y revisiones ordenadas por fecha/ID con analista, fecha, resolución y motivo | `REVIEW_ASSIGNED_EXTERNAL_REQUEST` + caso asignado a la persona autenticada |
| `POST /reviews` | JSON estricto `{"resolution":"EMITIR|OBSERVAR|NO_EMITIR","reason":"..."}`; respuesta 200 con historial confirmado | Misma capacidad/asignación + caso EN_REVISION + sesión/CSRF |
| `GET /certificate.pdf` | PDF adjunto en memoria; nombre seguro generado en backend | `DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE` + misma asignación/titularidad + solicitud EMITIDA con certificado |

No se concedieron capacidades nuevas: se activaron rutas para las ya previstas en la política H2. El director **no** recibe resolución, historial del analista ni descarga por consultar el caso; continúa viendo los estados individuales en su detalle administrativo. Un segundo analista con capacidades pero sin asignación obtiene 404; actor sin capacidad obtiene 403. Solicitudes internas, solicitudes de otro caso o participación/titular incompatible quedan excluidas por los JOIN y el alcance backend.

Las rutas y servicios se ensamblan únicamente en la configuración PDF del host H2 explícito (`syntheticPdfDemo` / `--synthetic-pdf`). No hay beans administrativos nuevos por escaneo en perfiles normales/WSO2. Se mantienen sesión, rechazo de cabeceras legacy y denegación por defecto. Respuestas nuevas con `Cache-Control: no-store`; PDF con tipo, tamaño, disposición y marcador de demostración.

### Resoluciones, historial e integridad

- **EMITIR:** crea revisión con analista/fecha backend, realiza **REGISTRADA → APROBADA → EMITIDA** y registra un único certificado. APROBADA es un paso de la misma transacción, **no** una aprobación adicional del director.
- **OBSERVAR:** revisión con motivo obligatorio; solicitud **OBSERVADA**, sin certificado.
- **NO_EMITIR:** revisión con motivo obligatorio; solicitud **DENEGADA**, sin certificado.
- EMITIR admite justificación opcional. Motivos limitados a 1000 caracteres y normalizados quitando espacios externos; no se imponen criterios de empleo, liquidación, publicación o elegibilidad. Se rechazan campos administrativos adicionales, valores de enum numéricos y motivos no textuales.
- Se conservan fechas de recepción/asignación/inicio y el estado **EN_REVISION del caso**, incluso tras resolver las tres solicitudes. No existe cierre automático ni comando de cierre.
- Cada comando exige permiso en servicio y bloquea primero el caso y luego la solicitud/participación, siempre con `id_analista=persona autenticada` y coincidencia caso/solicitud/titular/participación. El estado/revisión/certificado se guardan en una única transacción JDBC sobre la misma H2.
- En este incremento solo se admite **la primera decisión de una solicitud REGISTRADA**. No hay UPDATE/DELETE de revisiones. Historial existente se conserva; no se habilitó segunda revisión de OBSERVADA.
- Replay exacto de la decisión ya confirmada (misma solicitud, analista, resolución y motivo normalizado) devuelve la revisión/certificado originales, sin cambiar fecha o crear filas. Cambiar motivo/resolución o resolver un estado incompatible devuelve **409**. No se necesita una tabla de idempotencia adicional para esta única decisión permitida; el UUID de recepción conserva su función y no se reutiliza para revisar.
- Bloqueo y restricciones UNIQUE de CERTIFICADO previenen duplicación. Se probaron decisiones iguales y contradictorias concurrentes, y errores después de insertar certificado y después de la transición final: rollback completo a REGISTRADA, sin revisión/certificado parcial ni APROBADA persistida.

### Emisión persistida frente a PDF bajo demanda

La transacción de resolución **no genera el PDF**. Guarda únicamente revisión, estado, identificador `SYNTHETIC-EXT-LAB-{requestId}`, fecha e ID de certificado. Una descarga posterior:

1. Revalida permiso, caso/solicitud/asignación y certificado.
2. Obtiene una proyección consistente de datos actuales H2 del **solicitante** y su participación, nunca la persona del analista.
3. Construye los mismos `CertificateDocumentMetadata` y `CertificatePreviewContext` y reutiliza **`CertificatePdfGenerator`**, **`CertificatePreviewRenderer`**, los recursos gráficos cerrados de classpath y **`research-demo-v4` sin modificar**.
4. Renderiza fuera de la transacción de lectura y entrega bytes en memoria. No almacena PDF en Oracle, H2 ni en un archivo del servidor; el usuario sí puede guardar la descarga localmente.

Se preservan metadatos de emisión confirmados; las fechas no se regeneran al descargar. Un fallo del motor devuelve 503 y permite repetir **solo la descarga**, sin alterar ni duplicar una emisión/revisión confirmada. OBSERVADA/DENEGADA no ofrecen PDF y el endpoint también las rechaza.

La proyección admite las categorías existentes, datos específicos, funciones y fechas **propias de la participación**, sin sustituirlas por las del proyecto. Reutiliza los DTO existentes sin debilitar `VIEW_OWN_*` ni el filtro interno `id_caso IS NULL`. Es una representación con datos actuales de demostración, no una reconstrucción histórica institucional.

La tabla CERTIFICADO H2 conserva su omisión deliberada de firmante del laboratorio: **no se inventó director, firma ni validez institucional**. El campo/relación obligatorios de firmante del Oracle V2 no se modificaron ni se simulan como satisfechos institucionalmente. No hay nueva plantilla, BLOB de firma o migración.

### Interfaz

En el detalle administrativo aparecen tres editores independientes solo para el analista con capacidades:
- **Revisar solicitud / historial**, selector manual y motivo/justificación.
- **Confirmar decisión**, carga/bloqueo de doble envío y mensaje de éxito/conflicto.
- Ante respuesta incierta, **Reintentar la misma decisión** conserva resolución y motivo.
- Historial por solicitud, con fecha, analista y motivo. Una observada o denegada no presenta otra decisión, únicamente consulta.
- **Descargar PDF** solo cuando está emitida. Se comprueban tipo/tamaño/firma `%PDF-`, se utiliza nombre local seguro y se libera la URL Blob. Un error de descarga no reenvía la decisión.

La confirmación actualiza el detalle del caso. Recargar Angular permite reconstruir estados e historial desde H2; abrir cada historial vuelve a consultarlo. Al cambiar identidad/caso/solicitud se cancelan suscripciones y se limpian formularios, historial, decisiones pendientes y URLs temporales. Se conserva el distintivo discreto de demostración, temas y navegación existentes; el director no muestra estos editores.

### Pruebas focalizadas realmente ejecutadas

**104 pruebas backend aprobadas**, cero fallos/omisiones, **Gradle nativo 0**:

| Grupo | Casos |
|---|---:|
| Nuevo servicio de revisión/PDF: tres decisiones, motivos/fechas, replay, conflictos, alcance, transiciones/rollback, carreras concurrentes y texto del PDF | 15 |
| Nuevo HTTP H2: registro/asignación/inicio previos, tres resoluciones, historial, descarga, director/segundo analista, CSRF/validación/solicitudes internas y fallo técnico de PDF | 8 |
| Recepción existente (servicio y HTTP), incluida retirada del actor independiente y recorrido del director | 20 |
| Bandeja/asignación/inicio existentes (servicio y HTTP) | 20 |
| Política e identidad H2, incluido rechazo de `recepcion-demo` | 24 |
| Aislamiento de escaneo mock/WSO2 y mock habitual con fuente simulada | 4 |
| Flujo interno 8104/8105, transacciones, concurrencia y HTTP/PDF | 13 |

La comprobación PDF usa PDFBox sobre bytes reales y exige **“Exdocente Demo”**, **“Proyecto integral”**, identificador correcto y ausencia de “Analista Uno”. La prueba HTTP de fallo técnico fuerza 503 después de emitir y verifica que historial y replay permanecen idénticos.

**57 casos Angular con aserciones satisfactorias:** 13 editor de revisión, 3 cliente nuevo, 13 detalle administrativo, 12 recepción, 11 descarga interna y 5 catálogo/menú. Incluyen integración de tres editores, exclusión del director/WSO2, motivos, estado observado/denegado sin PDF, doble envío/replay, conflicto, cambio de identidad, Blob seguro y fallo técnico sin nueva decisión.

Karma requirió cierre asistido del grupo de pruebas propio (`exit=-15`): **no se afirma salida nativa exitosa**. Build `synthetic-pdf` correcto, con aviso CommonJS preexistente de `fast-sha256`. No se presenta esta automatización como una validación visual/manual del usuario. No se ejecutaron suites generales ni campañas Oracle.

Evidencias finales:
- Backend, comando y XML: **`/tmp/opencode/sigi-review-verified-_ywnashb/`**.
- Angular, comando/log y cierre: **`/tmp/opencode/sigi-review-angular-final-ot3au5ls/`**.
- Build: **`/tmp/opencode/sigi-external-review-build/`**.
- Respaldo selectivo previo y manifiesto: **`/tmp/opencode/sigi-review-before-qrt51955/`**.

### Archivos del incremento

Java principal, relativos a `backend/src/main/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `core/dto/administration/ExternalReviewDTO.java`, `core/controller/administration/ExternalReviewController.java`.
- Nuevos: `core/service/administration/{ExternalReviewAccess,ExternalReviewService,ExternalCertificatePdfService}.java`.
- Nuevos: `core/repository/administration/{ExternalReviewRepository,JdbcExternalReviewRepository,JdbcExternalCertificateSource}.java`.
- Ajustado: `config/MockSecurityConfig.java`.

Pruebas/ensamblaje, relativos a `backend/src/test/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `config/sigi4c/{ExternalReviewServiceTest,ExternalReviewHttpTest}.java`.
- Ajustados: `config/sigi4c/{Sigi4cDemoHost,Sigi4cAdministrativeCaseAccess,Sigi4cAdministrativeIdentityHttpTest}.java` y `security/MockSessionSecurityTest.java`.

Angular, relativos a `frontend/src/app/`:
- Nuevos: `modules/certificados/interfaces/external-review.interface.ts`, `modules/certificados/services/external-review.service.{ts,spec.ts}` y `modules/certificados/components/external-request-review/external-request-review.component.{ts,html,scss,spec.ts}`.
- Ajustados: `core/auth/auth.types.ts`, `modules/certificados/certificados.module.ts`, `modules/certificados/pages/administrative-cases/administrative-cases.component.{ts,html,spec.ts}`.
- Documentación: este plan y `docs/tesis/estado_actual.md`.

### Guía manual del incremento 4

**No se cerraron ni reiniciaron tus servicios.** El backend ya ejecutándose no carga las nuevas operaciones hasta que tú decidas reiniciarlo; hacerlo reconstruye H2 y elimina los casos de ese proceso. Cuando aceptes recrear el escenario:

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/backend
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 bash ./gradlew --offline --no-daemon syntheticPdfDemo
```

Angular existente con `serve --configuration=synthetic-pdf` recarga los cambios. Si no está funcionando, en otra terminal:

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/frontend
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

No lances copias adicionales sobre 18086/14206 ni uses perfiles Oracle/`bootRun`.

1. En **http://127.0.0.1:14206/login**, entra como **`director-demo`**; no existe acceso `recepcion-demo`.
2. **Registrar caso externo**: correo sintético, fecha pasada, asunto/resumen; consulta **`SYNTHETIC-EXT-1`** y selecciona **8301/8302/8303**. Registra y anota el ID del caso.
3. Sin cambiar sesión, en **Casos externos** abre el nuevo caso de **7701** y asígnalo a **Analista Uno**.
4. Cierra sesión y entra como **`analista-uno`**. En **Mis casos asignados** abre el caso y pulsa **Iniciar atención**, hasta ver EN_REVISION.
5. Localiza el editor de **participación 8301 (Proyecto)**, abre **Revisar solicitud / historial**, elige **EMITIR** y, opcionalmente, escribe `Revisión manual sintética del proyecto`. Pulsa **Confirmar decisión**. Comprueba solicitud EMITIDA y una revisión; pulsa **Descargar PDF** y abre el archivo descargado. Debe identificar al **Exdocente Demo**, el proyecto y la emisión sintética, sin firma institucional.
6. En **8302 (Libro)** elige **OBSERVAR**, motivo de ensayo `Falta precisar información del libro`, y confirma. Comprueba OBSERVADA, motivo en historial y ausencia de descarga.
7. En **8303 (Publicación)** elige **NO_EMITIR**, motivo `Decisión manual de no emisión para esta demostración`, y confirma. Comprueba DENEGADA, motivo e inexistencia de PDF.
8. Actualiza o recarga Angular. El caso debe seguir **EN_REVISION** y las solicitudes **EMITIDA / OBSERVADA / DENEGADA**. Abre sus historiales: cada una conserva su revisión; la observada no permite una segunda revisión todavía.
9. Opcional: entra como **`analista-dos`**. No verá ni podrá revisar/descargar el caso del primero, aunque conozca sus IDs. El director puede consultar los estados del caso, pero no resolver ni descargar el PDF.
10. Si falla únicamente la descarga, repite **Descargar PDF**, no registres otra decisión. Las fechas/ID del certificado y el historial no deben cambiar.

**Detenido al completar el incremento 4.** Aclaraciones, reapertura/segunda revisión, cierre, reasignación, correo real, adjuntos, firma institucional y nuevas reglas siguen fuera de alcance. Sin Oracle, Docker, cambios de scripts/esquema/DBML/fixture, plantilla v4, lógica interna o commits. Esperar comprobación personal del usuario antes del incremento 5.

## 13. Incremento 5 realizado — aclaración, segunda revisión y cierre

**2026-12-07.** El usuario confirmó manualmente y aprobó el incremento 4. Este incremento completa únicamente la demostración H2: **director aclara el libro observado → analista asignado realiza segunda revisión → cierre explícito**. `recepcion-demo` sigue retirado; no se introdujeron correo real, adjuntos, firma, reglas institucionales, reasignaciones o reapertura de DENEGADA.

### Endpoints y permisos

Prefijo **`/api/v1.0/private/administrative-cases`**:

| Operación | Contrato y capacidad |
|---|---|
| `GET /{caseId}/requests/{requestId}/clarification` | Director con **`REGISTER_EXTERNAL_CLARIFICATION`**. Devuelve estado, ID/motivo de la revisión OBSERVAR original y aclaración opcional. No concede el historial general, resolución, PDF o cierre del analista. |
| `POST /{caseId}/requests/{requestId}/clarification` | Misma capacidad, sesión/CSRF y cabecera UUID **`Idempotency-Key`**. Cuerpo estricto: `observedReviewId`, `reference`, `summary`. Actor/fecha del registro proceden del backend. |
| `POST /{caseId}/requests/{requestId}/reviews` | Servicio existente y **`REVIEW_ASSIGNED_EXTERNAL_REQUEST`**. La segunda decisión añade **`expectedReviewId`**, que debe coincidir con la revisión OBSERVAR vinculada a la aclaración. |
| `POST /{caseId}/close` | Analista asignado con **`CLOSE_ASSIGNED_EXTERNAL_CASE`**, sesión/CSRF y cuerpo exacto `{}`. Devuelve detalle con CERRADO y `closedAt`. |

Se concedió explícitamente **REGISTER_EXTERNAL_CLARIFICATION** al director 7602 con su rol backend esperado, separada de REGISTER_EXTERNAL_CASE y ASSIGN_EXTERNAL_CASE. El cierre usa la capacidad del analista ya preparada; el director no la recibe. Nuevas rutas/beans solo se ensamblan en el host H2 `syntheticPdfDemo`, nunca por escaneo en perfiles normales/WSO2. Las consultas mantienen `no-store`.

Analista distinto: sin aclaración de director y sin consulta/revisión/cierre/PDF de casos ajenos. La identidad y el alcance se resuelven en Spring Boot; Angular solo selecciona el caso/solicitud. Casos/solicitudes ajenos o incoherentes dan 404, falta de capacidad 403, datos inválidos 400 y comandos incompatibles 409.

### Representación mínima y límites de trazabilidad

V2 no tiene una entidad de aclaraciones. Se conserva **`SOLICITUD_CERTIFICADO.observacion`** y se le **anexa**, sin reemplazar el texto anterior, una línea con referencia, fecha backend, actor y resumen. No se modifica el motivo original de REVISION_ADMINISTRATIVA.

- Referencia: hasta **120** caracteres; resumen: hasta **700**. Son límites técnicos de esta demostración, no criterios institucionales.
- El texto anterior + la anotación deben caber completos en los **1000 caracteres V2**. Si no caben, la operación se rechaza y revierte; **no hay truncamiento silencioso**.
- Se añadió únicamente al fixture H2 **`DEMO_ACLARACION_REGISTRO`**: UUID único, caso, solicitud única, revisión OBSERVAR única, actor, fecha, referencia y resumen. Las FK apuntan a las tablas ya existentes; el servicio comprueba además que revisión/solicitud/caso/participación pertenecen al mismo titular.
- La tabla permite reconocer reintentos, conservar el vínculo preciso con la revisión y consultar referencia/resumen sin interpretar texto libre. Duplica esos datos operativos de la anotación V2, pero **no es una tabla institucional Oracle** ni una migración del modelo.
- La referencia manual **no se considera un Message-ID único** ni prueba de autenticidad del correo. La fecha corresponde al registro en el sistema, no a una recepción verificada por un proveedor. No hay adjuntos, correo íntegro ni evidencia criptográfica.
- Si se trasladase solo V2, quedaría la anotación textual, no toda la trazabilidad/idempotencia del recibo técnico. Una solución institucional requerirá un contrato aprobado específico. H2 y estos metadatos se pierden al reiniciar el proceso.

El alcance implementado es **una aclaración y una segunda revisión por solicitud**, suficientes para el recorrido autorizado. No se generalizaron ciclos ilimitados: si se volviera a OBSERVAR en la segunda decisión, no se admite otra aclaración en este prototipo ni se permite cerrar con esa solicitud pendiente. No es una regla institucional de elegibilidad.

### Transacciones, versiones y concurrencia

1. La aclaración exige caso EN_REVISION asignado y solicitud OBSERVADA con su primera revisión OBSERVAR, sin certificado. Bloquea **caso → solicitud**, inserta el recibo técnico, anexa observación y cambia únicamente esa solicitud **OBSERVADA → EN_REVISION**, todo en la misma transacción.
2. Mismo UUID, actor, caso/solicitud, revisión y contenido normalizado devuelve la aclaración existente sin cambiar fechas/estado. Cambiar el contenido con ese UUID o intentar una aclaración nueva para esa solicitud produce conflicto. Un replay exacto posterior al cierre solo reconoce el registro existente, nunca reabre.
3. La segunda revisión exige aclaración válida y `expectedReviewId` correcto. Reutiliza el mismo código de emisión: **EN_REVISION → APROBADA → EMITIDA**, revisión nueva y certificado único en una transacción; no duplica motor PDF o lógica favorable.
4. La revisión OBSERVAR permanece intacta y la segunda se inserta como otra fila. Primera decisión sin control de versión sigue compatible con el incremento 4 (`expectedReviewId` ausente/0).
5. Un reintento antiguo de OBSERVAR, sin versión, reconoce su revisión original y devuelve el estado actual **sin convertirse en una segunda decisión**. Una decisión diferente sin la versión válida se rechaza; repetir la segunda decisión confirmada no crea otra revisión/certificado.
6. El caso permanece EN_REVISION tras emitir la última solicitud. **No se cierra automáticamente.**
7. Aclaración, revisión y cierre comparten el orden de bloqueo caso → solicitudes. Se probaron reintentos iguales/contradictorios concurrentes, segunda emisión duplicada, cierre concurrente y cierre simultáneo con la segunda revisión.
8. Errores después de reabrir la solicitud, insertar el certificado o actualizar el cierre revierten por completo cada operación. Una segunda revisión fallida conserva aclaración, estado EN_REVISION y revisión OBSERVAR, permitiendo reintento.

### Validación del cierre

El servicio bloquea **todas** las solicitudes del caso en orden de ID, sin un INNER JOIN que pueda ocultar una relación incoherente. Comprueba:
- Caso EN_REVISION, asignado al analista autenticado y con al menos una solicitud.
- Coincidencia de titular del caso, solicitud y participación, incluida existencia de esta última.
- Cada EMITIDA tiene exactamente un certificado.
- DENEGADA o CERRADA_SIN_EMISION no tienen certificado.
- Cualquier REGISTRADA, EN_REVISION, OBSERVADA, APROBADA u otro estado incompatible bloquea el cierre.

No existe una acción nueva que produzca CERRADA_SIN_EMISION: solo se reconoce al validar. El cierre modifica únicamente estado/fecha de cierre backend; conserva recepción, asignación e inicio. Repetir el cierre de un caso consistente ya CERRADO devuelve la misma fecha, sin escribir de nuevo.

Después del cierre, director y analista conservan sus consultas autorizadas; el analista asignado conserva historiales y ambos PDF. **POST de nuevas decisiones se rechaza**, no hay reemisión/reapertura y las nuevas aclaraciones se bloquean.

### Interfaz

- **Director:** en la solicitud OBSERVADA, **Registrar aclaración** muestra el motivo original y formulario de referencia/resumen. Confirma EN_REVISION y conserva la aclaración en modo consulta, también tras la segunda emisión/cierre.
- **Analista:** el historial muestra aclaración y primera revisión; abre la segunda revisión y selecciona manualmente EMITIR. El control de versión se envía automáticamente. Historial final del libro: OBSERVAR y EMITIR.
- **Cerrar caso** aparece solo para el analista con capacidad y queda deshabilitado con pendientes. Tras confirmar muestra CERRADO y la fecha de cierre, conservando solicitudes/historiales/PDF.
- Doble envío bloqueado; ante respuesta incierta se conserva cuerpo/UUID/versión o el mismo comando de cierre. Cambiar identidad cancela suscripciones y limpia datos. Se mantienen tarjetas, temas, navegación y distintivo discreto existentes.

### Pruebas realmente ejecutadas

**148 pruebas backend focalizadas aprobadas**, cero fallos/omisiones, **Gradle nativo 0**:

| Grupo | Casos |
|---|---:|
| Nuevo servicio: aclaración, límites V2, segunda revisión/PDF, rollback, cierre, relaciones/certificados, replay, contradicciones y carreras concurrentes | 18 |
| Nuevo HTTP: recorrido completo, cuatro revisiones/dos certificados, consulta/descargas después del cierre, permisos, CSRF, versiones y revocación de rol | 7 |
| Revisión y PDF del incremento 4 | 23 |
| Registro/recepción del director | 20 |
| Bandeja, asignación e inicio | 20 |
| Política e identidad H2, incluido rechazo de `recepcion-demo` | 24 |
| Fixture y restricciones V2/H2 | 19 |
| Aislamiento mock/WSO2 y mock habitual con fuente simulada | 4 |
| Flujo interno 8104/8105, transacciones y HTTP/PDF | 13 |

Los PDF reales se inspeccionan con PDFBox: titular **Exdocente Demo**, nunca Analista Uno; el del libro contiene **Libro integral sin proyecto** y **SYNTHETIC-ISBN**. Se valida el resultado por caso: **3 solicitudes, 4 revisiones y 2 certificados** (excluyendo el certificado interno preexistente del fixture).

**79 casos Angular con aserciones satisfactorias:** 7 aclaración, 2 cliente de aclaración, 15 editor de revisión, 4 cliente de revisión, 17 detalle/bandeja/cierre, 6 cliente administrativo y 28 regresiones de recepción, descarga interna, catálogo y menú. Incluyen versión de segunda revisión, historial original, cierre explícito/pendientes, cambio de identidad y consulta tras CERRADO.

Karma requirió cierre asistido del grupo propio (`exit=-15`); **no se afirma éxito nativo del proceso**. Build `synthetic-pdf` correcto con aviso CommonJS preexistente de `fast-sha256`. Estas pruebas son automatizadas, **no una comprobación visual/manual propia**. No se ejecutaron auditorías/suites generales o campañas Oracle.

Evidencias: **`/tmp/opencode/sigi-followup-final-4f1pz2in/`** (backend, XML/comando), **`/tmp/opencode/sigi-followup-angular-final-nhrrnupi/`** (Angular/log/cierre), **`/tmp/opencode/sigi-followup-build/`** (build). Respaldo selectivo/manifiesto: **`/tmp/opencode/sigi-followup-before-aejmediu/`**.

### Archivos del incremento

Java principal, relativos a `backend/src/main/java/ec/edu/espe/sigi/certificates/`:
- Nuevos: `core/controller/administration/AdministrativeFollowupController.java`, `core/service/administration/{AdministrativeFollowupAccess,AdministrativeFollowupService}.java`, `core/repository/administration/{AdministrativeFollowupRepository,JdbcAdministrativeFollowupRepository}.java`.
- Ajustados: `core/dto/administration/{AdministrativeCaseDTO,ExternalReviewDTO}.java`; `core/repository/administration/{JdbcAdministrativeCaseRepository,ExternalReviewRepository,JdbcExternalReviewRepository}.java`; `core/service/administration/ExternalReviewService.java`; `core/controller/administration/ExternalReviewController.java`; `config/MockSecurityConfig.java`.

Pruebas/ensamblaje:
- `backend/src/test/resources/requests/sigi4c-http-fixture.sql`: únicamente nueva tabla técnica H2, sin cambiar las filas originales.
- Bajo `backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/`: nuevos `AdministrativeFollowupServiceTest.java` y `AdministrativeFollowupHttpTest.java`; ajustados `Sigi4cDemoHost.java`, `Sigi4cAdministrativeCaseAccess.java`, `Sigi4cDemoAdministrativePolicy.java`, `Sigi4cDemoAdministrativePolicyTest.java`, `Sigi4cAdministrativeIdentityHttpTest.java`.
- `backend/src/test/java/ec/edu/espe/sigi/certificates/security/MockSessionSecurityTest.java`.

Angular, relativos a `frontend/src/app/`:
- Nuevos: `modules/certificados/services/clarification.service.{ts,spec.ts}` y `modules/certificados/components/external-clarification/external-clarification.component.{ts,html,scss,spec.ts}`.
- Ajustados: `core/auth/auth.types.ts`, `modules/certificados/certificados.module.ts`, `modules/certificados/interfaces/{administrative-case,external-review}.interface.ts`, `modules/certificados/services/administrative-case.service.{ts,spec.ts}`, `modules/certificados/services/external-review.service.spec.ts`, `modules/certificados/components/external-request-review/external-request-review.component.{ts,html,spec.ts}`, `modules/certificados/pages/administrative-cases/administrative-cases.component.{ts,html,spec.ts}`.
- Documentación: este plan y `docs/tesis/estado_actual.md`.

### Arranque y comprobación manual hasta CERRADO

**No se cerraron ni reiniciaron tus servicios.** Para cargar los nuevos beans y la tabla técnica, tú debes decidir cuándo reiniciar el backend. **Ese reinicio reconstruye H2 y elimina los casos actuales**; luego hay que recrear el escenario aprobado del incremento 4 antes de probar la aclaración. No se aplicó DDL al proceso del usuario.

Backend, cuando hayas decidido sustituir la instancia anterior:

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/backend
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 bash ./gradlew --offline --no-daemon syntheticPdfDemo
```

Angular, solo si no está ya en modo `serve --configuration=synthetic-pdf`:

```bash
cd /home/erick/Downloads/Proyectos/sigi-certificados/frontend
/home/erick/.nvm/versions/node/v24.14.1/bin/node node_modules/@angular/cli/bin/ng.js serve --configuration=synthetic-pdf
```

No lanzar copias sobre 18086/14206 ni usar `bootRun`/perfiles Oracle.

1. Recrea el caso si reiniciaste H2: `director-demo` registra 7701 (`SYNTHETIC-EXT-1`) con 8301/8302/8303 y asigna a `analista-uno`; este inicia atención y confirma **8301 EMITIR, 8302 OBSERVAR con motivo y 8303 NO_EMITIR con motivo**. Guarda el ID real del caso.
2. Como **director-demo**, abre **Casos externos → detalle**. En el libro **8302 OBSERVADA**, pulsa **Registrar aclaración**. Comprueba el motivo original.
3. Introduce referencia **`CORREO-ACL-8302-01`** y resumen **`Se precisa la información bibliográfica del libro para esta demostración`**. Confirma. La solicitud pasa a **EN_REVISION**, sin nuevo caso/solicitud.
4. Cierra sesión y entra como **analista-uno**. Abre el caso y el historial/revisión de **8302**. Debes ver la aclaración y la revisión OBSERVAR original intacta.
5. Selecciona **EMITIR**, justificación opcional **`Segunda revisión manual tras la aclaración`**, y confirma. Comprueba **EMITIDA**, dos revisiones para el libro y su **Descargar PDF**. Abre el PDF y verifica exdocente, libro e ISBN.
6. El caso todavía debe estar **EN_REVISION**, no CERRADO automáticamente. Sus estados son EMITIDA/EMITIDA/DENEGADA. Antes de resolver el libro el botón de cierre debe permanecer deshabilitado.
7. Pulsa explícitamente **Cerrar caso**. Comprueba **CERRADO** y fecha de cierre, conservando recepción/asignación/inicio.
8. Actualiza o recarga Angular. Consulta historiales y descarga los PDF de 8301 y 8302: siguen disponibles; no debe haber formularios activos para nuevas decisiones. El caso tiene **tres solicitudes, cuatro revisiones y dos certificados**.
9. Opcional: director puede consultar CERRADO/aclaración, pero no resolver/cerrar/descargar; `analista-dos` no ve ni modifica el caso de `analista-uno`.

**Entrega detenida al completar el incremento 5.** Sin Oracle/SIGI4C/XEPDB1/Docker, cambios de DBML/esquema o scripts Oracle, firma institucional, nuevas plantillas, alteraciones de `research-demo-v4`, emisión interna 8104/8105, correo real, adjuntos, reasignaciones o commits. Esperar comprobación personal del usuario antes de presentar el flujo al tutor o plantear integración institucional.

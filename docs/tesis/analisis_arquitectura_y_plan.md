# Sistema de Certificados de Investigación ESPE: arquitectura y plan de adaptación

**Decisión propuesta para revisión:** conservar el host visual de SIGI y la arquitectura por capas. Sustituir el CRUD de demostración por un flujo centrado en la **participación**: consulta → solicitud individual → resolución cuando corresponda → emisión vinculada a una versión de firma → descarga. El primer incremento verificará la conexión de solo lectura, sin publicar la API ni tocar el esquema.

## 1. Alcance y fuentes

Este informe distingue cuatro clases de afirmaciones:

- **Verificado en el repositorio:** comportamiento deducible del código, configuración o DDL inspeccionados. No implica que se haya iniciado la aplicación o inspeccionado la instancia Oracle.
- **Confirmado en la documentación de tesis:** decisiones y resultados consignados en [AGENTS.md](../../AGENTS.md) y [estado_actual.md](estado_actual.md). Los ensayos en DBeaver documentan un caso cerrado, cuatro solicitudes, cuatro revisiones y tres certificados. Son antecedentes que preservar; no son datos para sembrar ni conteos de aceptación.
- **Propuesta:** diseño y tareas que requieren revisión del equipo antes de implementarse. Los nombres de archivos y recursos futuros son orientativos.
- **Pendiente institucional:** aspectos sin definición aprobada. Los ejemplos de los ensayos no establecen política de la ESPE.

Para el modelo se usan [modelo_v2.dbml](modelo_v2.dbml), el [DDL Oracle V2](../../database/referencia/esquema_oracle_v2.sql) y la [migración incremental](../../database/referencia/migracion_v2.sql). Las [convenciones](../../convenciones.md) rigen para capas, contratos y estilo; sus prescripciones sobre el esquema `CERTIFICADOS`, auditoría universal y secuencias corresponden a la plantilla. Prevalecen los nombres y restricciones físicos de `TESIS_ESPE`. El [ADR-001](../adr/ADR-001-host-module-boundary.md) conserva su vigencia para separar host y módulo. El [contexto histórico](contexto_historico.md) describe un diseño anterior de 16 tablas declarado como PostgreSQL en dbdiagram; no es la referencia de implementación.

## 2. Arquitectura actual — verificada en el repositorio

| Ubicación | Responsabilidad actual |
|---|---|
| `frontend/package.json`, `frontend/angular.json` | Angular 17 basado en NgModules, TypeScript, SCSS, PrimeNG 17.2, PrimeFlex, PrimeIcons y RxJS. El target local usa el proxy de desarrollo hacia la API. |
| `frontend/src/app/{app.module.ts,app-routing.module.ts}` | Host: registra interceptores, `/login`, el layout protegido y la carga diferida de `/certificados`. |
| `frontend/src/app/{layout,core,shared}` | Layout, topbar, sidebar, menú, breadcrumb, perfil y footer; autenticación, guard e interceptores en `core`; spinner compartido en `shared`. |
| `frontend/src/app/modules/certificados/` | Módulo de negocio con routing propio. Solo existe la página `pages/certificate-list/`, un servicio HTTP, interfaces de API y un modelo de estado del ejemplo. |
| `backend/build.gradle`, `backend/src/main/resources/` | Java 17, Spring Boot 3.3.4, Gradle, Spring Data JPA/Hibernate, `ojdbc11`, Flyway Oracle, Spring Security, Bean Validation, MapStruct y Lombok. Propiedades comunes y perfiles `mock` y `wso2`. |
| `backend/src/main/java/ec/edu/espe/sigi/certificates/` | `CertificatesApplication` inicia el host; `config/` y `security/` resuelven infraestructura e identidad. `core/` separa controladores, DTO, mappers, servicios, repositorios, modelo y excepciones. |
| `database/referencia/` | Exportaciones DDL, migración, consultas de investigación y ensayos. Son referencias separadas de los scripts Flyway empaquetados por Spring. |

**Flujo implementado.** La página Angular consulta `GET /api/v1.0/private/certificates` y pagina el resultado en el navegador. El formulario permite alta, edición y borrado lógico. `CertificateController` delega en `CertificateService`, que gestiona transacciones, auditoría y duplicidad de código; `CertificateRepository` filtra por `audit.recordStatus`. `CertificateMapper` convierte entre entidad y DTO. Existe un manejador global de excepciones. No se encontraron flujos V2 de solicitud, revisión, emisión o descarga PDF implementados.

### Login simulado

1. `core/auth/login/login.component.ts` muestra tres opciones: `ADMIN`, `INTERNAL_REQUESTER` y `EXTERNAL_REQUESTER`; preselecciona `ADMIN`. No solicita contraseña.
2. `core/service/auth.service.ts` guarda perfil y rol en `localStorage`, normalmente con el mismo `mock.user` para las tres opciones, y navega a `/certificados`. Al recargar restaura la sesión local. En mock no verifica la identidad consultando `/private/me`.
3. `core/guards/auth.guard.ts` comprueba la sesión de Angular. `core/interceptor/api-interceptor.service.ts` añade `X-Mock-User` y `X-Mock-Role` a las peticiones. Spring, mediante `security/MockAuthFilter.java`, las convierte en autoridades del `SecurityContext`. Si no se envían cabeceras, el filtro asigna por defecto `mock.user` y `ADMIN`.
4. `config/MockSecurityConfig.java` exige autenticación para rutas privadas; el CRUD no comprueba rol, titularidad de la participación ni asignación del caso. `core/controller/identity/MeController.java` expone la identidad del contexto en `/api/v1.0/private/me`. En el perfil alternativo `wso2` el backend realiza introspección de tokens opacos. Su presencia en la plantilla no acredita una integración institucional aprobada.

## 3. Componentes reutilizables — decisiones propuestas

| Decisión | Componentes | Justificación |
|---|---|---|
| **Conservar** | Host Angular, routing diferido, layout, temas, traducciones, navegación, spinner y servicios de notificación/confirmación PrimeNG. | Mantienen el diseño institucional durante el desarrollo. SIGI podrá sustituir el host si las páginas de negocio consumen los servicios sin importar el layout. |
| **Adaptar** | `p-table`, `p-tag`, `p-dialog`, `p-dropdown`, botones y formularios reactivos de `certificate-list`. | Sirven para portafolio, bandejas y revisiones. La paginación y los filtros pasarán al servidor; las etiquetas representarán estados V2 y las acciones dependerán del recurso y permiso. |
| **Conservar** | Patrón controller → service → repository, DTO, MapStruct, validaciones, transacciones y `GlobalExceptionHandler`. | Ya hay separación entre persistencia y HTTP. Se puede incorporar el dominio por incrementos sin exponer entidades JPA ni duplicar infraestructura. |
| **Adaptar** | Host de seguridad, `/private/me`, interceptor y controles de navegación. | El módulo necesita una persona identificada y permisos por operación; el selector actual solo simula un perfil visual. El contrato de identidad debe seguir siendo reemplazable por SIGI. |
| **Reemplazar en la ruta de tesis** | `Certificate`, `CertificateRepository`, `CertificateService`, `CertificateController`, DTO y cliente CRUD, formulario libre y estados `ACTIVE/REVOKED`. | Un certificado V2 registra una emisión, no una ficha editable. Cambiar el esquema por defecto no corrige referencias explícitas ni crea las relaciones con solicitud y firmante. |
| **Excluir del arranque de tesis** | Compose de demostración, migraciones Flyway de ejemplo y carga inicial. | Aprovisionan o modifican una base distinta. La adaptación utiliza la base Oracle existente; no requiere borrar scripts ni objetos históricos. |

## 4. Integración con Oracle

### Qué cambia entre los esquemas

**Verificado en el código:** la única clase `@Entity` es `core/model/certificates/Certificate.java`. Su `@Table` apunta a `CERTIFICADOS.CERTIFICATE` y su generador a `CERTIFICADOS.SEQ_CERTIFICATE`. `Audit` es `@Embeddable`; `RecordStatus` y `CertificateStatus` son enums. La tabla de la demo tiene código, nombre, descripción, estado y auditoría. La tabla real `TESIS_ESPE.CERTIFICADO` tiene `ID_CERTIFICADO`, `ID_SOLICITUD`, `IDENTIFICADOR`, `FECHA_EMISION` e `ID_DIRECTOR_FIRMANTE`. No tiene borrado lógico, nombre editable, ruta ni contenido PDF.

**Inventario contrastado en DBML y DDL.** La última columna indica cómo se propone consumir las 17 tablas; no se plantea crear un CRUD por tabla.

| Área | Tablas de `TESIS_ESPE` | Mapeo y uso previstos |
|---|---|---|
| Identidad (3) | `PERSONA`, `ROL`, `PERSONA_ROL` | Cédula única, identificador docente opcional y PK compuesta persona–rol. Resolver al actor sin inferir estado laboral: no existe esa columna. |
| Investigación (3) | `PROYECTO_INVESTIGACION`, `ACTIVIDAD_CERTIFICABLE`, `ACTIVIDAD_PROYECTO` | La participación directa en proyecto es una categoría propia. El puente actividad–proyecto tiene PK compuesta, observación y admite que una actividad tenga cero o varios proyectos. |
| Detalles (4) | `LIBRO`, `PUBLICACION`, `GRUPO_INVESTIGACION`, `RED_INVESTIGACION` | Cada detalle tiene PK propia y FK única `ID_ACTIVIDAD`. Unir por esa FK, conservar campos opcionales y obtener el nombre común de la actividad. |
| Participación (2) | `PARTICIPACION`, `PARTICIPACION_FUNCION` | El `CHECK` exige exactamente un destino: actividad o proyecto. Las funciones tienen PK compuesta; varias funciones no multiplican participaciones. Fechas opcionales e inicios distintos permiten distinguir períodos. La unicidad no excluye todos los solapamientos. |
| Tramitación (3) | `CASO_ADMINISTRATIVO`, `SOLICITUD_CERTIFICADO`, `REVISION_ADMINISTRATIVA` | `ID_CASO` nulo en la vía interna. Las FK compuestas vinculan participación y caso con su solicitante. La pareja persona–participación es única. Las revisiones forman un historial por solicitud. |
| Firma y emisión (2) | `DIRECTOR_FIRMANTE`, `CERTIFICADO` | Firma PNG/JPEG almacenada como BLOB por versión. `UX_DIR_UNICO_ACTIVO` impone **como máximo** un activo, no garantiza que exista uno vigente. Solicitud e identificador son únicos en `CERTIFICADO`; la FK identifica la versión usada. |

**Propuesta JPA.** Mapear nombres físicos explícitos y usar la identidad Oracle allí donde el DDL declara `GENERATED BY DEFAULT AS IDENTITY`, sin crear secuencias. Representar las tres PK compuestas; en solicitudes evitar mapear dos veces como modificable el `ID_PERSONA` compartido por las FK. Usar `Long` para identificadores `NUMBER(10,0)`, `BigDecimal` para `SJR`, literales de estado compatibles con los `CHECK` y conversiones expresas para `DATE` y `TIMESTAMP(6)` sin zona. Consultar CLOB/BLOB solo cuando el caso de uso necesite el contenido; una bandeja de firmantes solo requiere metadatos.

### Configuración de arranque que debe protegerse

- **Hoy:** `application.properties` tiene `spring.jpa.hibernate.ddl-auto=none`, pero también `spring.flyway.enabled=true` y `spring.flyway.locations=classpath:db/migration`. `spring.flyway.clean-disabled=true` impide `clean`, no `migrate`. Los perfiles `application-mock.properties` y `application-wso2.properties` repiten el datasource, valores de acceso por defecto y el esquema `CERTIFICADOS` para Hibernate y Flyway.
- **Efecto de los scripts:** `backend/src/main/resources/db/migration/V1__create_certificate_table.sql` crea tabla, secuencia e índice; `V2__seed_certificate.sql` inserta una fila y confirma la transacción. Ninguno corresponde al modelo de tesis. Por separado, `database/referencia/migracion_v2.sql` documenta la transición **16 → 17** con DDL Oracle y commits implícitos; no es un instalador para una V2 poblada.
- **Propuesta:** fijar `spring.flyway.enabled=false`, mantener `spring.jpa.hibernate.ddl-auto=none` y establecer `spring.sql.init.mode=never` para la tesis. Separar datasource y autenticación; exigir destino y credenciales externos, sin fallback a la demo. Configurar Hibernate para `TESIS_ESPE` y retirar las referencias Flyway de demo de los perfiles utilizados. No activar baseline, copiar SQL de referencia a `db/migration` ni cambiar el propietario de los scripts. Los permisos efectivos de Oracle son la protección frente a escrituras; `@Transactional(readOnly=true)` no los sustituye.

## 5. Arquitectura propuesta

**Límite de integración.** El host aporta sesión, layout, proveedores HTTP y notificaciones. El módulo Angular conserva su entrada en `modules/certificados/certificados-routing.module.ts`, los contratos en `interfaces/` y los clientes tipados en `services/`. En Spring, los casos de uso viven bajo `core/{controller,service,repository,model,dto,mapper}`; se agrupan por función **dentro de cada capa**. La identidad se obtiene del contexto de seguridad y se vincula a `PERSONA` en el servidor. No se accede a tablas de otros módulos SIGI.

| Caso de uso | Responsabilidad del backend | Vista o acción Angular |
|---|---|---|
| Consultar investigación | Repositorios con proyecciones paginadas y parámetros; servicio de consulta de solo lectura; controlador que devuelve DTO de resumen y detalle. Tomar como referencia A05, B08–B09, C18–C23 y E30 de [consultas_investigacion.sql](../../database/referencia/consultas_investigacion.sql). | Portafolio por participación y detalle por categoría. Los proyectos por departamento se obtienen de sus participantes directos; no se presentan como adscripción oficial. |
| Registrar solicitudes | DTO de entrada con las participaciones seleccionadas. El servicio verifica titularidad, vía y duplicados; devuelve identidad y estado de cada solicitud. En una selección múltiple, documentar el resultado transaccional del lote. | Selección y seguimiento. Mostrar que ya existe solicitud sin equiparar «sin solicitud» con «elegible». |
| Atender casos y revisar | Servicios de caso y revisión para recepción, asignación, seguimiento y resolución individual. Añadir revisiones sin sobrescribir las anteriores. Validar actor, asignación y estado en servidor. | Bandeja de casos, solicitudes del caso e historial por solicitud. Observar una no bloquea la resolución independiente de las demás. |
| Gestionar firmantes | Servicio que cierra la vigencia anterior e inserta una nueva versión en una transacción. Repositorio con consultas separadas de metadatos e imagen. | Vista autorizada de historial y cambio de firmante. No incluir el BLOB en respuestas de listado. |
| Emitir | Servicio común para ambas vías. Verificar resolución aplicable y firmante vigente, fijar su versión, insertar certificado y marcar la solicitud `EMITIDA` en una transacción. Coordinar con la revisión externa cuando corresponda. | Listado y detalle de emitidos. Sin acciones genéricas para editar o eliminar una emisión. |
| Descargar PDF | Controlador privado de descarga y servicio de generación a partir de plantilla, datos Oracle e imagen de la versión asociada. Entregar `application/pdf`; una nueva descarga no genera otra emisión. | Botón de descarga sobre el certificado autorizado. Sin almacenamiento del PDF en Oracle ni firma electrónica criptográfica. |

Los controladores validan el contrato HTTP; los repositorios no deciden elegibilidad. Las restricciones Oracle son el respaldo final ante concurrencia. Una comprobación previa de existencia por sí sola no evita la doble solicitud o emisión: usar transiciones condicionadas o bloqueos adecuados e informar conflictos sin exponer SQL.

## 6. Seguridad

| Riesgo observado o derivado del modelo | Control propuesto y verificación |
|---|---|
| El mock confía en el navegador y concede administrador sin cabeceras. El perfil por defecto es `mock`; las salvaguardas de producción dependen de declarar el entorno correctamente. | Activación explícita solo en desarrollo; rechazar identidades ausentes o no reconocidas. Usar identidades de prueba conocidas por el servidor y capacidades mapeadas desde roles autorizados. Probar la denegación por defecto y el rechazo del mock fuera de desarrollo. |
| Autenticación no equivale a permiso sobre una participación, caso o PDF. No se ha aprobado una equivalencia entre `ADMIN` y analista, asignador o director. | Comprobar titularidad o atribución en cada operación de lista, detalle y descarga; no aceptar el actor ni sus roles como autoridad desde el DTO. Probar con dos personas distintas y un analista no asignado. El guard y el menú solo orientan la navegación. |
| El interceptor añade credenciales sin restringirse al destino de la API; `/private/me` contempla datos personales adicionales. | Limitar cabeceras al origen y ruta de API previstos; minimizar atributos en DTO y logs. Mantener WSO2 inactivo hasta validar su configuración con SIGI, incluidos flujo OAuth, HTTPS y destinatario del token. |
| Compose y propiedades incluyen valores de ejemplo; `bootRun` puede cargar variables de `.env`. | No reutilizar la cuenta propietaria ni valores por defecto. Inyectar secretos fuera del repositorio. Comprobar permisos con el administrador, sin probar escrituras en el esquema histórico. |
| La firma es una imagen reutilizable y la FK de emisión no valida por sí sola su vigencia o contenido. | Autorizar carga y uso, validar tipo y que la imagen sea decodificable y no vacía; restringir su lectura al flujo necesario. No servirla como recurso estático ni sobrescribir versiones utilizadas. Probar emisión sin vigente, rotación concurrente y descarga tras la rotación. |

## 7. Plan incremental — sujeto a aprobación

Las rutas `core/` se refieren al paquete Java indicado en la sección 2; `pages/` y `services/` de frontend pertenecen a `frontend/src/app/modules/certificados/`. Cada fase se puede dividir en entregas pequeñas por caso de uso. Las pruebas de escritura o concurrencia requieren una **copia Oracle V2 desechable y autorizada**. No usar los ensayos históricos como fixtures ni ejecutarlos desde el build.

| Fase | Dependencias y archivos principales previstos | Pruebas y criterio de aceptación |
|---|---|---|
| **1. Conexión de lectura** | Cuenta y destino confirmados. `backend/src/main/resources/application*.properties`, prueba optativa de conexión en `backend/src/test/java/` y `backend/README.md`. | Prueba de configuración sin red y comprobación JDBC optativa de la sección 8. Se reconoce el destino y se verifica lectura sin iniciar el servidor. |
| **2. Identidad y aislamiento de la demo** | Fase 1 y correspondencia de usuarios de desarrollo. `security/MockAuthFilter.java`, `config/MockSecurityConfig.java`, `MeController.java`, repositorios de persona/rol, host Angular `core/`, routing del módulo y `pages/certificate-list/`. | Pruebas MVC y Angular de identidad y permisos: 401 sin identidad, 403 sin autorización. El CRUD de demo no está expuesto en tesis y entrar al módulo no consulta `CERTIFICADOS.CERTIFICATE`. |
| **3. Portafolio y consultas** | Fase 2. Modelos de investigación, `core/{repository,service,controller,dto,mapper}` para consultas, `pages/participations/`, servicio HTTP y routing. | Comparar proyecciones con SQL de referencia en datos controlados. Cubrir cinco categorías, dos funciones, dos períodos, actividad sin proyecto y actividad con varios. Cada participación ocupa una sola fila y se respeta el alcance autorizado. |
| **4. Solicitudes internas** | Fase 3 y copia autorizada. `core/model/requests/`, repositorio, servicio, controlador y DTO de solicitudes; selección en `pages/participations/` y seguimiento en `pages/requests/`. | JUnit, MVC e integración Oracle: selección múltiple, participación ajena, duplicado y peticiones concurrentes. Una solicitud por participación, sin caso en la vía interna; un fallo no deja resultados parciales inadvertidos ni aprueba automáticamente. |
| **5. Casos externos y revisiones** | Fases 2–4 y capacidades administrativas acordadas. Paquetes `cases` y `reviews` en las capas de `core/`; `pages/cases/`. | Un caso admite varias solicitudes de la misma persona. Probar asignación, observación, denegación, nueva revisión tras aclaración y cierre con pendientes. Se conserva la historia y cada solicitud se resuelve individualmente sin segunda aprobación. El camino favorable se completa en fase 7. |
| **6. Firmantes versionados** | Fases 1–2, permiso administrativo e imágenes de prueba. Paquetes `signers` en modelo, repositorio, servicio, DTO y controlador; `pages/signers/`. Se puede desarrollar en paralelo a 4–5. | Pruebas de imagen inválida, fechas, ausencia de vigente y dos activaciones simultáneas. Un fallo en el alta revierte el cambio anterior; como máximo queda un activo, sin alterar la imagen histórica. |
| **7. Emisión transaccional** | Fases 4–6; escenario de prototipo identificado o criterio aprobado, y formato de identificador acordado. Reemplazo del `Certificate.java` de demo y su cadena de repositorio, servicio, mapper, DTO y controlador; vista de emitidos. | Probar vías interna y externa, ausencia de firmante, fallo intermedio y reintentos. El resultado confirmado es una solicitud emitida con un único certificado y su firmante exacto, o ninguna emisión parcial. Observar o denegar no genera certificado. |
| **8. PDF descargable** | Fase 7; contenido y plantilla aprobados o maqueta marcada como provisional. Servicio de PDF, plantilla en `backend/src/main/resources/`, controlador de descarga y acción Angular. Evaluar licencia y aprobar la dependencia antes de cambiar `backend/build.gradle`. | Verificar contenido por categoría, caracteres en español, identificador y firma tras cambiar de director. El usuario autorizado descarga un PDF legible; otro usuario no puede acceder. Reintentar no reemite ni guarda archivo o ruta en Oracle. |

**Base de pruebas:** `CertificateServiceTest.java` solo cubre creación con auditoría y borrado lógico mediante Mockito. El spec Angular localizado es de `not-found`; `frontend/angular.json` referencia un `karma.conf.js` ausente y `package.json` declara lint sin target correspondiente. Antes de usar pruebas de interfaz como evidencia, verificar el runner. Por fase, combinar pruebas unitarias de servicios, MVC para contratos/permisos, Oracle para restricciones físicas y pruebas Angular de componentes y clientes HTTP. Registrar resultados en `estado_actual.md` al verificar cada entrega; actualizar OpenAPI cuando cambie el contrato.

## 8. Primera tarea de programación propuesta

**Objetivo:** demostrar que el datasource previsto para el backend llega al servicio/PDB correcto y puede leer el modelo existente. No necesita servidor web, endpoint nuevo, entidad JPA, acceso a datos personales ni motor PDF.

1. **Preparar la configuración compartida** descrita en la sección 4. Verificar sin red que ni los perfiles ni la configuración efectiva del ensayo habilitan Flyway, DDL de Hibernate o scripts de inicialización. Exigir destino y credenciales externos; no leer `.env` desde la prueba ni duplicar un segundo datasource con valores fijos.
2. **Preparar una prueba JDBC de ejecución optativa**, por ejemplo `backend/src/test/java/ec/edu/espe/sigi/certificates/OracleReadOnlyConnectionTest.java`, usando `ojdbc11` y la misma configuración de conexión que usaría la aplicación. La suite ordinaria no debe intentar conectarse. La ejecución contra Oracle requiere autorización, destino esperado y una cuenta distinta del propietario con permisos de lectura, sin DML ni DDL.
3. **Verificar mediante `SELECT` solamente:** contrastar servicio y contenedor con `SYS_CONTEXT`; cotejar en `ALL_TABLES`, filtrando por `OWNER='TESIS_ESPE'`, los **17 nombres esperados** de la sección 4; ejecutar `SELECT ID_PERSONA FROM TESIS_ESPE.PERSONA WHERE 1=0`. La última consulta verifica resolución y permiso sobre una tabla sin recuperar filas. Un health verde o `SELECT 1 FROM DUAL` no demuestra esos dos hechos.
4. **Aceptar** si la prueba identifica el destino, reconoce el conjunto esperado y valida lectura sin publicar HTTP ni crear historial Flyway. Debe fallar de forma comprensible con servicio incorrecto o visibilidad incompleta, sin mostrar credenciales ni datos de personas. Ante un fallo, informar la diferencia y detener la prueba: no reparar el esquema, conceder permisos automáticamente ni ejecutar la migración. Esta prueba no certifica aún los mapeos JPA ni los flujos de negocio.

## 9. Decisiones pendientes

| Quién debe validar | Decisión | Cuándo bloquea |
|---|---|---|
| Responsable de Oracle y equipo | Servicio/PDB esperado, cuenta de lectura, visibilidad de las tablas y disponibilidad posterior de una copia autorizada para pruebas de escritura. | La conexión efectiva de fase 1; la copia se necesita antes de probar la fase 4. |
| Equipo con responsables del proceso | Vínculo inequívoco identidad–persona y matriz de capacidades: quién puede consultar a terceros, asignar, revisar, administrar firmantes y descargar. No deducirlos de los tres roles de demo. | Antes de exponer datos V2 o habilitar las operaciones correspondientes. |
| Institución | Criterios definitivos de elegibilidad por categoría y tratamiento de datos incompletos. Un estado de proyecto, ISBN/DOI ausente o condición de los ensayos no autoriza por sí solo una emisión o denegación. | Antes de automatizar decisiones como política institucional. La consulta de hechos registrados puede avanzar. |
| Institución y equipo | Contenido por categoría, plantilla visual, formato del identificador y expectativa de fidelidad en una descarga posterior. V2 conserva la versión de firma, pero no congela todos los nombres, datos académicos ni la versión de la plantilla. | Identificador antes de la emisión; contenido y fidelidad antes de aceptar el PDF definitivo. No se presupone un cambio de esquema. |
| Responsables de SIGI | Contrato futuro de identidad, roles y habilitación real de Mi ESPE/WSO2. | Integración institucional posterior; no bloquea el prototipo local ni la primera tarea. |

La aprobación inicial puede limitarse a la fase 1. Demostrar conectividad de lectura no autoriza escrituras, la ejecución de ensayos ni la puesta en marcha del flujo de emisión.

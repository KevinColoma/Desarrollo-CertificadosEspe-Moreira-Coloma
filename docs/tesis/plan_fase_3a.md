# Fase 3A — Diseño del backend de consultas de investigación

**Estado:** diseño aprobado con la autorización provisional indicada en la sección 6. Véase el [cierre de implementación](cierre_fase_3a.md) para el estado y los resultados de las pruebas.

**Alcance:** consultar, en modo de solo lectura, las participaciones de investigación de la persona autenticada.

**Decisión central:** la unidad del portafolio es `TESIS_ESPE.PARTICIPACION`. Cada `ID_PARTICIPACION` ocupa una fila del listado, aunque tenga varias funciones, corresponda a una actividad con varios proyectos o represente un reingreso al mismo grupo.

Se proponen dos operaciones: **listar mis participaciones** y **consultar una de mis participaciones**. Ambas requieren un permiso de aplicación y obtienen el titular de la identidad resuelta por el backend. El listado pagina participaciones en Oracle; el detalle recupera las colecciones por separado. Ninguna operación determina elegibilidad.

## 1. Análisis de tablas y relaciones

Se contrastaron [el modelo V2](modelo_v2.dbml), [el DDL Oracle](../../database/referencia/esquema_oracle_v2.sql), [las consultas de investigación](../../database/referencia/consultas_investigacion.sql) y [la migración de referencia](../../database/referencia/migracion_v2.sql). Para arquitectura y seguridad se revisaron [AGENTS.md](../../AGENTS.md), [el análisis de arquitectura](analisis_arquitectura_y_plan.md), [el estado actual](estado_actual.md), [las convenciones](../../convenciones.md), [el ADR-001](../adr/ADR-001-host-module-boundary.md) y las clases vigentes del backend.

El análisis arquitectónico inicial describe un mock basado en cabeceras y un CRUD activo. **Ese diagnóstico es histórico:** el código actual reconstruye la identidad desde una sesión del servidor y mantiene fuera de JPA la entidad de demostración. El diseño parte de las fases 2A–2C validadas.

| Tabla o relación | Hecho verificado en el DDL | Consecuencia para la consulta |
|---|---|---|
| `PARTICIPACION` → `PERSONA` | `ID_PERSONA` es una FK obligatoria. La PK es `ID_PARTICIPACION`. | Filtrar sobre `PARTICIPACION.ID_PERSONA` desde la primera consulta. No hace falta recuperar datos personales para listar. |
| `PARTICIPACION` → proyecto **o** actividad | `CK_PART_XOR` exige exactamente uno entre `ID_PROYECTO` e `ID_ACTIVIDAD`. | Si hay proyecto directo, la categoría API es `PROYECTO`; en el otro caso se toma `ACTIVIDAD_CERTIFICABLE.CATEGORIA`. |
| `PARTICIPACION` y períodos | Inicio y fin son opcionales. `CK_PART_FECHAS` compara ambos si existen. `UQ_PART_PERSONA_DEST_INICIO` incluye persona, destino e inicio. | El mismo destino puede reaparecer en períodos distintos. No agrupar por destino ni interpretar un fin nulo como prueba de vigencia. |
| `PARTICIPACION_FUNCION` | PK compuesta `(ID_PARTICIPACION, FUNCION)`; `DESCRIPCION` opcional. | Una participación tiene cero o varias funciones. Una función como «Director» describe esa participación; no concede permisos. |
| `PROYECTO_INVESTIGACION` | Nombre y estado obligatorios; código, fechas y observación de estado opcionales. | Mostrar el estado registrado tanto para el proyecto directo como para cada proyecto asociado. |
| `ACTIVIDAD_CERTIFICABLE` | `CATEGORIA` admite `LIBRO`, `PUBLICACION`, `GRUPO`, `RED`. Nombre obligatorio; descripción `CLOB` opcional. | El nombre de las cuatro categorías procede de esta tabla. No leer el `CLOB` en la página. |
| `ACTIVIDAD_PROYECTO` | PK compuesta `(ID_ACTIVIDAD, ID_PROYECTO)`; observación propia del vínculo. | Una actividad puede tener cero, uno o varios proyectos. Un vínculo **no** crea una participación directa de la persona en ese proyecto. |
| `LIBRO`, `PUBLICACION`, `GRUPO_INVESTIGACION`, `RED_INVESTIGACION` | Cada tabla tiene PK propia y una FK obligatoria y única `ID_ACTIVIDAD`. | Unir por `ID_ACTIVIDAD`, nunca por igualdad entre la PK del subtipo y la PK de la actividad. La unicidad es por tabla: no obliga a que exista la ficha correspondiente ni garantiza coherencia entre tablas de subtipos. |

El estado de participación se conserva como `REGISTRADA`, `COMPLETADA`, `ABANDONADA` o `ANULADA`. El de proyecto se conserva como `CREADO`, `EN_EJECUCION`, `EN_CIERRE`, `LIQUIDADO`, `CERRADO`, `EN_PROCESO_DE_BAJA`, `DADO_DE_BAJA` u `OTRO`. El estado institucional de un grupo o red es otro campo; tampoco debe traducirse a estado de participación.

## 2. Arquitectura propuesta del backend

Mantener Java 17, Spring Boot 3, Spring Data JPA y la separación del ADR-001. Bajo `ec.edu.espe.sigi.certificates`, la responsabilidad se distribuiría así:

| Ubicación propuesta | Responsabilidad |
|---|---|
| `security/` | Adaptar el `Authentication` ya validado a un actor de consulta con `personId` y permisos efectivos. Es el único punto que necesita conocer `MockPrincipal`. |
| `core/controller/research/ParticipationController` | Exponer los dos `GET`, validar el contrato HTTP y devolver DTO con `Cache-Control: no-store`. |
| `core/service/research/ParticipationQueryService` | Obtener el actor del servidor, exigir el permiso, invocar exclusivamente consultas acotadas al titular y ensamblar el resultado dentro de `@Transactional(readOnly = true)`. Sus métodos públicos no reciben un `personId` elegido por el llamador. |
| `core/repository/research/ParticipationQueryRepository` | Repositorio Spring Data de lectura, con proyecciones para página, total, cabecera de detalle, funciones y proyectos vinculados. Usar un fragmento con `EntityManager` si se necesita componer filtros y orden. No exponer `findAll`, `findById` sin titular, `save` ni `delete`. |
| `core/model/research/` | Mapear las nueve tablas de investigación de la sección 1, reutilizando `core.model.identity.Person`. |
| `core/dto/research/`, `core/mapper/research/` | Contratos de página, resumen y detalle; conversión explícita de proyecciones a DTO, sin recorrer asociaciones JPA durante la serialización. |

**Mapeos propuestos.** `Participation` tiene un `ManyToOne` obligatorio a `Person` y dos `ManyToOne` opcionales a `ResearchProject` y `ResearchActivity`, sujetos al XOR físico. `ParticipationFunction` y `ActivityProject` siguen el patrón existente de `PersonRole`: `@EmbeddedId` y `@MapsId` para las FK que forman parte de la PK. `Book`, `Publication`, `ResearchGroup` y `ResearchNetwork` tienen PK propia y un `OneToOne` hacia `ResearchActivity` por la FK única. No hacen falta colecciones inversas en `Person` ni en los destinos para servir estos casos de uso.

Usar nombres físicos explícitos, `schema = "TESIS_ESPE"`, entidades `@Immutable`, asociaciones `LAZY` y sin cascadas. Usar `Long` para `NUMBER(10,0)`, incluido `H_INDEX`, y `BigDecimal` para `SJR NUMBER(10,4)`. Proponer `LocalDateTime` sin zona para Oracle `DATE`: puede contener hora hasta segundos. Así se conservan los valores y el orden de dos inicios del mismo día, sin inventar UTC ni truncar datos.

**Ampliación controlada del escaneo.** `IdentityPersistenceConfig` hoy usa `@EntityScan(basePackageClasses = Person.class)` y `@EnableJpaRepositories(basePackageClasses = PersonRepository.class)`. Ampliar **esa misma configuración** con `Participation.class` y `ParticipationQueryRepository.class` como segundos marcadores. No escanear `core.model` ni `core.repository` completos. Mantener excluidos `core.model.certificates.Certificate`, `CertificateRepository`, su servicio y su controlador. El metamodelo esperado sería de **12 entidades: las tres actuales de identidad y las nueve nuevas**.

Mantener `TESIS_APP_RO`, el esquema `TESIS_ESPE`, `ddl-auto=none`, `spring.flyway.enabled=false`, `spring.sql.init.mode=never`, el pool de lectura y `open-in-view=false`. La barrera efectiva frente a escrituras es la cuenta Oracle; la transacción de lectura y la interfaz restringida del repositorio la complementan.

## 3. Diseño de endpoints REST

Prefijo: `ApiConstants.API_V1 + ApiConstants.PRIVATE`, actualmente `/api/v1.0/private`. Los nombres de recursos, parámetros y propiedades JSON siguen las convenciones en inglés; los valores de categoría y estado conservan el vocabulario del modelo.

| Método y ruta | Resultado |
|---|---|
| `GET /api/v1.0/private/me/participations` | Página de participaciones propias de las cinco categorías. |
| `GET /api/v1.0/private/me/participations?category=PUBLICACION` | El mismo recurso, filtrado en Oracle antes de contar y paginar. No requiere cinco controladores. |
| `GET /api/v1.0/private/me/participations/{participationId}` | Detalle de una participación propia. El ID identifica el recurso, no al titular. |

**Parámetros del listado:**

| Parámetro | Propuesta |
|---|---|
| `category` | Opcional. Uno de `PROYECTO`, `LIBRO`, `PUBLICACION`, `GRUPO`, `RED`. |
| `participationStatus` | Opcional. Uno de los cuatro estados de participación del DDL. Combinable con `category` mediante `AND`. Sin filtro se incluyen todos. |
| `page`, `size` | Página desde `0` hasta `2147483647`; tamaño por defecto `20`, admisible `1–100`. Calcular el desplazamiento con aritmética de 64 bits. |
| `sort` | Un único par `campo,dirección`. Campos iniciales: `startDate`, `name`, `participationId`; direcciones `asc` y `desc`. Predeterminado: `startDate,desc`. Para fechas, `NULLS LAST` en ambos sentidos; si el campo no es la PK, desempatar por `ID_PARTICIPACION ASC`. |

No se acepta `personId`, `ID_PERSONA`, cédula, alias ni rol como parámetro. En los recursos nuevos, rechazar parámetros desconocidos, repetidos o inválidos con `400`. El detalle acepta únicamente su parámetro de ruta: entero positivo dentro del rango de `NUMBER(10,0)`.

**Respuestas:**

- `200` con `items: []` si no hay participaciones o coincidencias. Una página posterior a la última también devuelve `200`, sin elementos y con el total filtrado correcto.
- `400` por filtros, orden, paginación o identificador mal formados. No corregirlos silenciosamente.
- `401` sin sesión válida; `403` si el actor autenticado carece del permiso. Ninguno de esos casos debe llegar al repositorio de investigación.
- `404` con el mismo cuerpo «Participación no encontrada» para ID ajeno o inexistente. No hacer una segunda consulta global para distinguirlos.
- `503` si Oracle no está disponible al reconstruir la identidad o consultar el portafolio; no convertir un fallo en página vacía. Los errores inesperados siguen siendo `500`.

Para errores MVC, reutilizar `ApiErrorDTO` (`summary`, `message`, `errors`). El `GlobalExceptionHandler` existente tiene un manejador genérico de `Exception`: prever tratamiento específico para errores de conversión/validación y de disponibilidad, para que no terminen como `500`. Conservar las respuestas actuales de los filtros de seguridad y no exponer SQL, datos de terceros ni trazas.

## 4. DTO y campos propuestos

| DTO | Campos |
|---|---|
| `ParticipationPageResponseDTO` | `items`, `page`, `size`, `totalElements`, `totalPages`. El total cuenta participaciones después de aplicar titular y filtros. |
| `ParticipationSummaryResponseDTO` | `participationId`, `category`, `name`, `participationStatus`, `startDate`, `endDate`, `directProjectStatus`, `functions` (lista de nombres). |
| `ParticipationDetailResponseDTO` | Identificación, categoría, nombre, estado y período de la participación; además `observation`, `functions` (objetos con `name`, `description`), `directProject`, `activity` y `relatedProjects`. |
| Proyecto directo | `projectId`, `code`, `name`, `status`, `startDate`, `endDate`, `settlementDate`, `statusObservation`. |
| Proyecto relacionado | `projectId`, `code`, `name`, `status`, `linkObservation`. Esta última procede del puente, no del proyecto ni de la participación. |
| Actividad | `activityId`, `name`, `description`, `categoryDetails`. La categoría de la participación discrimina la forma de `categoryDetails`. |

**Campos de `categoryDetails`:**

- `LIBRO`: `bookId`, `isbn`, `publisher`, `edition`, `language`, `publicationDate`.
- `PUBLICACION`: `publicationId`, `doi`, `journal`, `publicationDate`, `sjr`, `quartile`, `hIndex`, `issn`. Los indicadores son los registrados para la publicación/revista; no son métricas de la persona.
- `GRUPO`: `groupId`, `code`, `institutionalStatus`.
- `RED`: `networkId`, `scope`, `institutionalStatus`.

**Semántica de ausencia:** para un proyecto directo, `directProject` está presente, `activity` es `null` y `relatedProjects` es `[]`. Para una actividad, `directProject` y `directProjectStatus` son `null` en los DTO que los incluyen, incluso si tiene proyectos asociados. Sin vínculos o funciones, devolver `[]`; para campos opcionales sin dato, `null`. Si falta la fila de subtipo esperada, conservar la actividad y devolver `categoryDetails: null`. Una ficha existente con todos sus atributos opcionales nulos sí devuelve objeto: su PK permite distinguir ambos casos.

No incluir `personId`, cédula, correo, otros participantes, situación de solicitudes ni un indicador `eligible` o `canRequest`.

## 5. Estrategia para evitar duplicados y N+1

**Listado: hasta tres consultas de investigación por petición**, independientemente de que la página tenga una o cien participaciones:

1. Obtener la página desde `PARTICIPACION`, uniendo solo sus destinos de cardinalidad máxima uno. Obtener el total con el mismo titular y los mismos filtros.
2. Si la página contiene filas, traer **todas sus funciones en una sola consulta** usando los IDs de esa página y el titular. Agrupar en memoria por `ID_PARTICIPACION` sin alterar el orden original.
3. No cargar proyectos asociados, subtipos ni descripción `CLOB` en el listado. Si la página está vacía, omitir la consulta de funciones.

**Detalle: hasta tres consultas de investigación.** Una cabecera con la participación, el proyecto directo o la actividad y su ficha de subtipo; una consulta de funciones y, solo para una actividad, otra de proyectos asociados. Las tres aplican el titular. Si la cabecera no existe en ese ámbito, terminar inmediatamente.

Por ejemplo, **dos funciones y tres proyectos vinculados producen una participación, dos funciones y tres proyectos**, no seis filas del portafolio. No usar `JOIN FETCH` de colecciones con paginación, ni `DISTINCT` en Java después de paginar. Tampoco dividir la cadena de `LISTAGG` de A05 para fabricar un arreglo: la consulta por lote conserva cada función como dato independiente y permite recuperar su descripción.

El presupuesto de consultas se mide en el repositorio de investigación. La revalidación de persona y roles que ya hace el filtro de autenticación se mide por separado; el servicio no debe repetirla.

## 6. Matriz de permisos aplicable

Antes de la fase 3A, `MockAuthFilter` ya revalidaba la selección de sesión mediante `MockIdentityService` e `IdentityQueryService`, construía `MockPrincipal(personId, …)` y concedía únicamente `VIEW_OWN_CONTEXT`. `MockSecurityConfig` protegía `GET /private/me` con esa autoridad y terminaba en `denyAll()`. Los roles Oracle incluidos en `/me` no son autoridades de negocio.

**Política provisional aprobada:** conceder `VIEW_OWN_PARTICIPATIONS` exclusivamente si la persona vinculada a la sesión tiene el rol Oracle `DOCENTE`. Una persona con varios roles lo recibe si entre ellos está `DOCENTE`; los demás roles no lo conceden por sí solos. La capacidad permite consultar **solo sus filas**. Ningún cargo, alias ni función académica concede acceso a terceros. Esta decisión regula el prototipo y no define la política institucional.

| Actor o condición | `/private/me` | Lista y detalle propios | Detalle ajeno |
|---|---|---|---|
| Sin sesión, sesión expirada o vínculo de sesión invalidado | `401` | `401` | `401` |
| Actor válido solo con `VIEW_OWN_CONTEXT` | Comportamiento actual | `403` | `403` sin buscar el ID |
| Actor válido con ambos permisos | Contexto propio | `200` para lista y detalle existente | `404`, igual que un ID inexistente |
| Rol adicional, desconocido o función «Director» | Se mantienen los roles informativos del contexto | Ninguna ampliación del alcance | Ningún acceso |
| Perfil `wso2` sin integración persona–portafolio aprobada | Conservar el contrato existente | Recursos 3A no habilitados | Ningún acceso |

**Aplicación:** ampliar únicamente la asignación de autoridades del servidor y los dos matchers `GET` de las rutas de lista y detalle del perfil mock, antes de `denyAll()`. Mantener login, rotación, CSRF, revalidación, logout y rechazo de cabeceras antiguas. `/me` puede anunciar la nueva autoridad efectiva con la estructura JSON existente. El servicio exige el permiso y obtiene el ID del actor; el repositorio recibe ese valor como parámetro enlazado obligatorio en lista, total, detalle y colecciones. No llamar por HTTP a `/me` desde el backend ni deducir el ID de `getUsername()`.

El perfil WSO2 actual utiliza `anyRequest().authenticated()`: **no basta con proteger la ruta en `MockSecurityConfig`**. Propuesta mínima: registrar el controlador 3A únicamente con el adaptador local habilitado (`mock`); así no existe un handler de portafolio en `wso2`. El servicio de consulta y los repositorios no necesitan conocer el perfil. Probar expresamente la ausencia de exposición por el perfil alternativo.

## 7. Consultas SQL de referencia

SQL de diseño para Oracle 19c/XE 21c; no se ejecutó en esta fase. `:owner_id` siempre procede del actor autenticado. Las consultas A04–A06 orientan el listado y su conteo; C14, C16, C18–C25 y E31 orientan los detalles. B08–B10 son consultas departamentales o de integrantes, no consultas propias. De E30 interesa distinguir estado de participación y de proyecto; su unión a solicitudes queda fuera de 3A.

**Página, con el orden predeterminado:**

```sql
SELECT p.id_participacion,
       CASE WHEN p.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END AS categoria,
       COALESCE(pr.nombre, a.nombre) AS nombre,
       p.estado AS estado_participacion,
       p.fecha_inicio_participacion, p.fecha_fin_participacion,
       pr.estado AS estado_proyecto_directo
FROM tesis_espe.participacion p
LEFT JOIN tesis_espe.proyecto_investigacion pr
       ON pr.id_proyecto = p.id_proyecto
LEFT JOIN tesis_espe.actividad_certificable a
       ON a.id_actividad = p.id_actividad
WHERE p.id_persona = :owner_id
  AND (:category IS NULL OR
       CASE WHEN p.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END = :category)
  AND (:status IS NULL OR p.estado = :status)
ORDER BY p.fecha_inicio_participacion DESC NULLS LAST, p.id_participacion ASC
OFFSET :row_offset ROWS FETCH NEXT :page_size ROWS ONLY
```

**Total filtrado:** el proyecto directo no necesita unirse para determinar su categoría. Compartir la construcción de los predicados con la página para evitar divergencias.

```sql
SELECT COUNT(*)
FROM tesis_espe.participacion p
LEFT JOIN tesis_espe.actividad_certificable a
       ON a.id_actividad = p.id_actividad
WHERE p.id_persona = :owner_id
  AND (:category IS NULL OR
       CASE WHEN p.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END = :category)
  AND (:status IS NULL OR p.estado = :status)
```

**Funciones de la página o del detalle:** `:page_ids` representa una colección de parámetros enlazados por Hibernate; para el detalle contiene un único ID. No enviar una lista vacía ni concatenar valores en SQL.

```sql
SELECT f.id_participacion, f.funcion, f.descripcion
FROM tesis_espe.participacion p
JOIN tesis_espe.participacion_funcion f
  ON f.id_participacion = p.id_participacion
WHERE p.id_persona = :owner_id
  AND p.id_participacion IN (:page_ids)
ORDER BY f.id_participacion, f.funcion
```

**Cabecera del detalle:** cada unión aporta como máximo una fila. Los predicados de categoría dentro de `ON` conservan una actividad sin ficha e impiden presentar metadatos de otro subtipo.

```sql
SELECT p.id_participacion, p.estado AS estado_participacion, p.observacion,
       p.fecha_inicio_participacion, p.fecha_fin_participacion,
       pr.id_proyecto, pr.codigo AS codigo_proyecto, pr.nombre AS nombre_proyecto,
       pr.estado AS estado_proyecto, pr.fecha_inicio, pr.fecha_fin,
       pr.fecha_liquidacion, pr.observacion_estado,
       a.id_actividad, a.categoria, a.nombre AS nombre_actividad, a.descripcion,
       l.id_libro, l.isbn, l.editorial, l.edicion, l.idioma,
       l.fecha_publicacion AS fecha_libro,
       u.id_publicacion, u.doi, u.revista, u.fecha_publicacion AS fecha_publicacion,
       u.sjr, u.cuartil, u.h_index, u.issn,
       g.id_grupo, g.codigo AS codigo_grupo, g.estado_institucional AS estado_grupo,
       r.id_red, r.alcance, r.estado_institucional AS estado_red
FROM tesis_espe.participacion p
LEFT JOIN tesis_espe.proyecto_investigacion pr ON pr.id_proyecto = p.id_proyecto
LEFT JOIN tesis_espe.actividad_certificable a ON a.id_actividad = p.id_actividad
LEFT JOIN tesis_espe.libro l
       ON l.id_actividad = a.id_actividad AND a.categoria = 'LIBRO'
LEFT JOIN tesis_espe.publicacion u
       ON u.id_actividad = a.id_actividad AND a.categoria = 'PUBLICACION'
LEFT JOIN tesis_espe.grupo_investigacion g
       ON g.id_actividad = a.id_actividad AND a.categoria = 'GRUPO'
LEFT JOIN tesis_espe.red_investigacion r
       ON r.id_actividad = a.id_actividad AND a.categoria = 'RED'
WHERE p.id_persona = :owner_id
  AND p.id_participacion = :participation_id
```

**Proyectos vinculados de una actividad propia:** el endpoint no acepta `activityId`. El camino autorizado parte de la participación solicitada.

```sql
SELECT pr.id_proyecto, pr.codigo, pr.nombre, pr.estado,
       ap.observacion AS observacion_vinculo
FROM tesis_espe.participacion p
JOIN tesis_espe.actividad_proyecto ap ON ap.id_actividad = p.id_actividad
JOIN tesis_espe.proyecto_investigacion pr ON pr.id_proyecto = ap.id_proyecto
WHERE p.id_persona = :owner_id
  AND p.id_participacion = :participation_id
ORDER BY pr.nombre, pr.id_proyecto
```

Las proyecciones pueden implementarse con SQL nativo parametrizado en el repositorio. Para el orden, seleccionar expresiones fijas de una lista permitida; nunca insertar el texto de `sort` en la sentencia. En la implementación se pueden omitir los predicados de filtros ausentes en vez de enlazar nulos, conservando la misma semántica en página y total.

## 8. Plan incremental de implementación

| Paso posterior a la aprobación | Entrega verificable |
|---|---|
| 1. Fijar contrato y política | Aplicar la matriz aprobada de la sección 6 y documentar los campos públicos, las fechas y los límites. |
| 2. Incorporar persistencia de lectura | Mapear las nueve entidades y PK compuestas; ampliar el escaneo mediante marcadores. Verificar el metamodelo exacto y la ausencia del CRUD antiguo en ambos perfiles. |
| 3. Implementar listado y conteo | Proyecciones, filtros, orden determinista y lote de funciones. Validar períodos, páginas vacías y número de consultas antes de publicar la ruta. |
| 4. Implementar detalle propio | Cabecera con los cuatro subtipos, funciones y vínculos de actividad. Validar dueño e ID en todas las consultas y en la ruta de ausencia. |
| 5. Conectar permiso y HTTP | Integrar con el actor actual, habilitar solo los dos `GET`, traducir errores y verificar que WSO2 no expone los recursos. Publicar el contrato REST al aprobarlo. |
| 6. Verificar y cerrar | Ejecutar la suite local y, con autorización, la verificación Oracle de solo lectura. Registrar resultados, cobertura real y limitaciones en el cierre de 3A. |

No se necesita migración, una tabla auxiliar, una vista nueva, un cambio en Angular ni acceso al dominio de solicitudes para completar estos pasos.

## 9. Pruebas y criterios de aceptación

| Caso | Criterio de aceptación |
|---|---|
| Persona autenticada con participaciones | Lista y detalle usan el `personId` resuelto por el backend. No aparecen filas, funciones ni vínculos privados de otra persona. |
| Persona sin participaciones; filtro sin coincidencias | `200`, `items: []`, `totalElements: 0`. Para una página fuera de rango con coincidencias se conserva el total real. |
| ID ajeno frente a inexistente | Dos actores con participaciones distintas: el detalle propio devuelve `200`; el ajeno y el inexistente devuelven el mismo `404` y cuerpo. No se consultan hijos tras fallar la cabecera. |
| Cinco categorías | Un caso por `PROYECTO`, `LIBRO`, `PUBLICACION`, `GRUPO`, `RED`. Verificar nombre, origen del estado, filtro, total y ficha correspondiente. |
| Varias funciones y varios proyectos | Con dos funciones y tres proyectos, el listado tiene una fila y el total aumenta en uno; el detalle devuelve exactamente dos funciones y tres vínculos, con sus observaciones. |
| Actividad sin proyecto y datos incompletos | La actividad permanece en la página; `relatedProjects: []`. ISBN, DOI, indicadores, códigos y fechas nulos siguen siendo nulos. Una ficha ausente no elimina la participación. |
| Períodos diferentes y fechas iguales o nulas | Dos reingresos al mismo destino conservan IDs distintos. El desempate por PK evita repeticiones u omisiones entre páginas sobre datos estables. Probar también fecha con hora. |
| Paginación y filtros combinados | Con `size=1`, recorrer todas las páginas y comparar IDs y total con una consulta de control bajo el mismo titular. Probar las dos direcciones, los nulos, el último elemento y la página posterior. |
| Estados históricos | `ANULADA` y `ABANDONADA` aparecen sin filtro; un proyecto no liquidado conserva su estado. Ninguna respuesta infiere elegibilidad. |
| Validación y errores | `400` para parámetros de identidad, categoría inválida, tamaño fuera del límite, orden no permitido e ID inválido. Caída del datasource: `503`; nunca `200` con datos parciales. |
| Autenticación y autorización | `401` sin sesión, `403` sin permiso; una sesión sustituida o cerrada no recupera la cartera anterior. Conservar CSRF del login/logout, rotación, rechazo de cabeceras heredadas y denegación del CRUD. |
| Escaneo, perfiles y rendimiento | Metamodelo de 12 entidades; ningún bean del CRUD antiguo. Sin controlador 3A en WSO2. El número de consultas del portafolio permanece acotado al cambiar el tamaño de página; no se selecciona el `CLOB` en el listado. |

**Estrategia de ejecución posterior:**

- **Sin Oracle:** JUnit/Mockito para ensamblado, nulos y autorización; MockMvc con la cadena de seguridad para contratos y aislamiento; conservar las verificaciones actuales de `OracleConfigurationTest` y `MockSessionSecurityTest`. Actualizar las aserciones que hoy exigen exactamente tres entidades o un único permiso para que verifiquen el **nuevo conjunto exacto**, sin debilitar las pruebas de seguridad.
- **Con Oracle, optativa y autorizada:** seguir el patrón de `OracleIdentityReadOnlyTest`. Comparar IDs, totales, períodos, funciones y vínculos con `SELECT` de control sobre datos existentes usando `TESIS_APP_RO`. No fijar «Carlos tiene diez participaciones» como requisito permanente ni hacer depender la suite ordinaria de Oracle.
- Si un escenario no existe en los datos disponibles, cubrir su comportamiento con datos sintéticos en las pruebas locales y registrar que falta la validación física de ese caso. No cargar fixtures, modificar filas históricas ni ejecutar los scripts de ensayo para conseguir cobertura. Una prueba con repositorios simulados no acredita por sí sola la compatibilidad del SQL con Oracle.

## 10. Riesgos y decisiones pendientes

| Punto de revisión | Propuesta o límite |
|---|---|
| **Política institucional de acceso** | El prototipo ya tiene una política aprobada para esta fase: solo `DOCENTE` puede leer su propio portafolio. Cualquier ampliación requiere una decisión posterior; ninguna asignación habilita lectura ajena en 3A. |
| **Hora en Oracle `DATE`** | Conservarla inicialmente como fecha-hora ISO local sin zona. Si la institución requiere mostrar solo día, decidirlo en el contrato de presentación; no truncar los datos usados para ordenar o distinguir períodos. |
| **Ficha de subtipo incompleta** | Informar los datos comunes y `categoryDetails: null`. No cambiar de categoría por una fila presente en otra tabla, ocultar la participación ni reparar Oracle desde la consulta. |
| **Consistencia entre lecturas** | El orden total evita duplicados sobre datos estables. Bajo `READ COMMITTED`, la página y su total son sentencias distintas; cambios concurrentes de otra aplicación también pueden desplazar filas entre peticiones. No prometer una instantánea histórica. Si se exige esa garantía, revisar el diseño antes de implementarla. |
| **Volumen y tamaño del detalle** | Verificar con lectura autorizada la cardinalidad real, el coste del conteo y el volumen del `CLOB`. No proponer índices, truncamientos silenciosos ni cambios físicos sin evidencia y aprobación separada. |
| **Compatibilidad y aceptación** | Las construcciones elegidas son compatibles por diseño con Oracle 19c/XE 21c. Registrar qué versión se probó realmente; una ejecución en XE 21c no es evidencia de ejecución en 19c. |
| **Elegibilidad institucional** | Queda fuera de 3A. No exigir proyecto asociado o liquidado, ISBN, DOI, fechas completas ni un estado determinado para mostrar una participación. |

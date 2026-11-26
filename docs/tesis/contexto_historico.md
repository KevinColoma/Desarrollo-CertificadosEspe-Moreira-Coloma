# Contexto del proyecto — Sistema de Certificados de Investigación ESPE

> **Documento de transferencia para continuar el proyecto en otro chat o modelo.**  
> Última actualización del contexto: 18 de noviembre de 2026.  
> Estado: resumen de trabajo, no especificación institucional definitiva.

## Instrucciones para el modelo que reciba este documento

Utiliza este archivo como contexto base para continuar el proyecto. Respeta las decisiones marcadas como **confirmadas** y no recuperes reglas que fueron revocadas. Distingue siempre entre:

- **Confirmado:** decisión tomada en el trabajo o ratificada por el tutor.
- **Provisional:** criterio útil para el prototipo, pero aún no validado institucionalmente.
- **Pendiente:** aspecto que requiere consulta, evidencia o implementación.

No inventes requisitos ni afirmes que una regla está implementada en Oracle solo porque aparece como nota en el DBML. Antes de cambiar el modelo, explica el motivo, el impacto y las alternativas. El usuario prefiere comprender y justificar las decisiones antes de modificar SQL o el diseño.

---

## 1. Propósito y alcance

El proyecto es una tesis en el contexto de la **ESPE (Universidad de las Fuerzas Armadas)**. Busca diseñar y desarrollar un prototipo/módulo que facilite la consulta de información de investigación y la emisión de certificados relacionados con la participación de docentes y determinado personal en actividades de investigación.

El sistema contempla actividades como participación en proyectos, escritura de libros, publicaciones, grupos de investigación y redes de investigación. La base de datos debe permitir registrar las actividades, relacionarlas con proyectos cuando corresponda, identificar a sus participantes, gestionar solicitudes y registrar los certificados emitidos.

### Alcance actual de la tesis

El trabajo se ha concentrado en el **modelo relacional de base de datos, su implementación en Oracle y las pruebas con datos simulados**, además de explicar el flujo del proceso y la lógica de negocio al tutor.

No existe todavía una especificación institucional completa y definitiva. Los requisitos iniciales proceden de reuniones, apuntes y documentos compartidos. Por eso, el modelo es una propuesta de diseño que debe revisarse iterativamente con el tutor y, cuando sea posible, con los responsables institucionales.

Los archivos Excel proporcionados por la universidad se consideran **fuentes de datos de ejemplo para simular y comprender la información**, no una lista exhaustiva ni una restricción que determine por sí sola todas las tablas del modelo.

## 2. Actores y flujos del proceso

### 2.1. Solicitud interna — docente o personal activo

1. La persona accede a una simulación del ingreso institucional «Mi ESPE».
2. El prototipo permite buscarla mediante un identificador institucional (por ejemplo, cédula o identificador de docente, según se defina).
3. El sistema consulta sus proyectos, participaciones y actividades certificables.
4. La persona selecciona una participación o actividad y solicita el certificado correspondiente.
5. Si cumple las reglas, el sistema puede emitir el certificado sin crear un caso administrativo.
6. El certificado se genera como PDF para descarga local. No se almacena el archivo PDF ni su ruta en la base de datos.

**Importante:** la autenticación institucional real no forma parte del modelo actual; el acceso «Mi ESPE» es una simulación del prototipo. La emisión automática para personas activas es parte del flujo esperado, pero no está completamente representada ni garantizada por el esquema actual.

### 2.2. Solicitud externa — antiguo docente o personal

1. La persona que ya no mantiene acceso institucional envía un correo a la Unidad de Investigación.
2. El correo/caso se registra como un `caso_administrativo`.
3. El Director de la Unidad de Investigación asigna el caso a un analista.
4. El analista revisa la información y los requisitos; puede resolver la solicitud sin una segunda aprobación del director.
5. Un mismo caso puede contener varias solicitudes individuales de certificados.
6. Cada solicitud se evalúa por separado y puede terminar emitida, observada o no emitida.
7. Se registran fechas para medir los tiempos de atención.

**Confirmado:** un correo/caso puede agrupar varias solicitudes individuales; no debe asumirse que un caso equivale a un único certificado. El analista asignado puede resolver sin una segunda aprobación.

### 2.3. Fechas del caso

La tabla `caso_administrativo` contempla:

- `fecha_recepcion`
- `fecha_asignacion`
- `fecha_inicio_atencion`
- `fecha_cierre`

Estas fechas permiten calcular tiempos entre recepción, asignación, comienzo de atención y cierre.

---

## 3. Categorías certificables y reglas de negocio

Las cinco categorías actuales son:

1. Participación en proyectos de investigación.
2. Escritura de libros.
3. Publicaciones.
4. Grupos de investigación.
5. Redes de investigación.

La categoría independiente y ambigua «grupos» fue descartada.

### Reglas confirmadas

- **Participación directa en un proyecto:** requiere un proyecto asociado.
- **Libro, publicación, grupo de investigación o red de investigación:** puede existir con cero, uno o varios proyectos asociados.
- La relación entre actividades certificables y proyectos es muchos-a-muchos y se representa con `actividad_proyecto`.
- Cada actividad/participación seleccionada genera un certificado independiente. Por ejemplo, si una persona solicita certificados para dos libros, se generan dos certificados, no uno combinado.
- Los datos institucionales de participación se consideran confiables/validados. Por eso se descartó añadir campos redundantes como `fuente_registro` o `estado_verificacion`.
- La tabla `participacion` conserva un estado conceptual para representar el ciclo de vida de la participación.
- El PDF se genera para descarga local; no se almacena en la base de datos.

### Criterios provisionales y pendientes

- **Publicaciones asociadas a proyectos en ejecución:** se considera provisionalmente que podrían certificarse si la publicación, la autoría y los demás requisitos están acreditados, aunque el proyecto no esté liquidado. Esta interpretación debe consultarse/confirmarse con la institución.
- **Estado de participación:** se han considerado `REGISTRADA`, `COMPLETADA`, `ABANDONADA` y `ANULADA`. La fuente institucional que permita determinar abandonos o retiros todavía está pendiente.
- **Personas activas:** falta definir la fuente oficial y la regla para determinar si una persona es activa y, por tanto, puede utilizar el flujo interno automático.
- No debe volver a aplicarse la regla anterior de que **todas** las categorías necesitan un proyecto liquidado: esa regla fue revocada después de la revisión con el tutor.

---

## 4. Modelo de datos vigente

La referencia de diseño vigente es el DBML denominado **«Certificado Corregido»**, proyecto `SistemaCertificadosESPE`, con motor declarado `PostgreSQL` en dbdiagram.io. Contiene **16 tablas**. Es el punto de partida para futuras revisiones, salvo que el usuario comparta una versión posterior.

### 4.1. Personas y roles

| Tabla | Propósito y campos principales |
|---|---|
| `persona` | Identidad de docentes/personal y usuarios relacionados. `id_persona` (PK), `cedula` (única y obligatoria), `id_docente` (único y opcional), `nombres`, `apellidos` (obligatorios), `correo`, `departamento`. No tiene `fecha_creacion`. |
| `rol` | Catálogo de roles. `id_rol` (PK), `nombre` (único y obligatorio), `descripcion`. |
| `persona_rol` | Relación N:M entre personas y roles. PK compuesta (`id_persona`, `id_rol`), ambas FK. |

### 4.2. Proyectos y actividades certificables

| Tabla | Propósito y campos principales |
|---|---|
| `proyecto_investigacion` | Proyecto institucional. `id_proyecto` (PK), `codigo` (único), `nombre` (obligatorio), `fecha_inicio`, `fecha_fin`, `estado` (`estado_proyecto`, obligatorio), `fecha_liquidacion`, `observacion_estado`. |
| `actividad_certificable` | Entidad común para las actividades que pueden generar certificados. `id_actividad` (PK), `categoria` (obligatoria), `nombre` (obligatorio), `descripcion`. Una actividad puede no estar asociada a proyectos o relacionarse con varios. |
| `actividad_proyecto` | Resuelve la relación N:M entre `actividad_certificable` y `proyecto_investigacion`. PK compuesta (`id_actividad`, `id_proyecto`), más `observacion`. |
| `libro` | Detalle específico de una actividad de categoría libro. `id_libro` (PK), `id_actividad` (FK obligatoria y única), `isbn`, `editorial`, `edicion`, `idioma`, `fecha_publicacion`. |
| `publicacion` | Detalle específico de una publicación. `id_publicacion` (PK), `id_actividad` (FK obligatoria y única), `doi`, `revista`, `fecha_publicacion`, `sjr`, `cuartil`, `h_index`, `issn`. Los indicadores bibliométricos son opcionales y describen principalmente a la revista. |
| `grupo_investigacion` | Detalle de grupo. `id_grupo` (PK), `id_actividad` (FK obligatoria y única), `codigo`, `estado_institucional`. El nombre se obtiene de `actividad_certificable.nombre`. |
| `red_investigacion` | Detalle de red. `id_red` (PK), `id_actividad` (FK obligatoria y única), `alcance`, `estado_institucional`. El nombre se obtiene de `actividad_certificable.nombre`. |

El patrón `actividad_certificable` + tablas de detalle permite compartir atributos comunes y almacenar atributos particulares por categoría. `actividad_proyecto` permite que libros, publicaciones, grupos o redes se relacionen con cero, uno o varios proyectos sin obligarlos a tener uno.

### 4.3. Participaciones y funciones

| Tabla | Propósito y campos principales |
|---|---|
| `participacion` | Vincula a una persona con un proyecto o una actividad. `id_participacion` (PK), `id_persona` (FK obligatoria), `id_proyecto` (nullable), `id_actividad` (nullable), `estado` (`estado_participacion`, obligatorio), `observacion`. Incluye índice/constraint UNIQUE sobre (`id_participacion`, `id_persona`) para la FK compuesta desde la solicitud. |
| `participacion_funcion` | Funciones que cumple una persona en una participación. PK compuesta (`id_participacion`, `funcion`); `funcion` es obligatoria y también existe `descripcion`. Ejemplos usados: Director e Integrante. |

**Regla prevista para `participacion`:** cada fila debe referenciar exactamente uno de estos destinos: un proyecto o una actividad, nunca ambos y nunca ninguno. Esta regla XOR está anotada en el diseño, pero debe verificarse que esté implementada como `CHECK` en Oracle o mediante otra validación.

### 4.4. Casos, solicitudes y certificados

| Tabla | Propósito y campos principales |
|---|---|
| `caso_administrativo` | Gestiona solicitudes externas recibidas por correo. `id_caso` (PK), `id_persona_solicitante` (FK obligatoria), `id_analista`, `id_asignador` (FK a persona), `fecha_recepcion` (obligatoria), `fecha_asignacion`, `fecha_inicio_atencion`, `fecha_cierre`, `estado` (`estado_caso`, obligatorio), `asunto`, `observacion`. |
| `solicitud_certificado` | Solicitud individual de certificado. `id_solicitud` (PK), `id_persona` (FK obligatoria), `id_participacion` (FK obligatoria), `id_caso` (nullable), `fecha_solicitud` (obligatoria), `estado` (`estado_solicitud`, obligatorio), `observacion`. Tiene UNIQUE (`id_solicitud`, `id_persona`) y UNIQUE (`id_persona`, `id_participacion`), además de FK compuesta (`id_participacion`, `id_persona`) hacia `participacion`. |
| `revision_administrativa` | Registra la evaluación administrativa. `id_revision` (PK), `id_solicitud` (FK obligatoria), `id_analista` (FK obligatoria a persona), `fecha_revision` (obligatoria), `resolucion` (`tipo_resolucion`, obligatoria), `motivo`. Puede almacenar varias revisiones por solicitud. |
| `certificado` | Registra la emisión. `id_certificado` (PK), `id_solicitud` (FK obligatoria y única), `identificador` (único y obligatorio), `fecha_emision` (obligatoria). No almacena ruta ni PDF. |

La FK compuesta desde `solicitud_certificado` a `participacion` asegura que la persona solicitante sea la propietaria de esa participación. El `id_caso` nullable permite solicitudes internas sin caso y solicitudes externas asociadas a un caso; la obligatoriedad condicional del caso aún debe reforzarse.

### 4.5. Relaciones principales

- `persona` 1:N `participacion`.
- `persona` N:M `rol`, mediante `persona_rol`.
- `proyecto_investigacion` 1:N `participacion` cuando la participación es de proyecto.
- `actividad_certificable` 1:N `participacion` cuando la participación corresponde a una actividad.
- `actividad_certificable` N:M `proyecto_investigacion`, mediante `actividad_proyecto`.
- `actividad_certificable` 1:0..1 con cada tabla de detalle (`libro`, `publicacion`, `grupo_investigacion`, `red_investigacion`), usando `id_actividad` único en cada detalle.
- `participacion` 1:N `participacion_funcion`.
- `caso_administrativo` 1:N `solicitud_certificado`.
- `persona` puede actuar como solicitante, analista o asignador en los casos, según las FK correspondientes.
- `solicitud_certificado` 1:N `revision_administrativa`.
- `solicitud_certificado` 1:0..1 `certificado` (por UNIQUE en `certificado.id_solicitud`).

---

## 5. Catálogos y estados del DBML

Los enums definidos en la versión de DBML de referencia son:

```text
estado_proyecto:
  EN_EJECUCION, EN_CIERRE, LIQUIDADO, CERRADO,
  EN_PROCESO_DE_BAJA, DADO_DE_BAJA, OTRO

estado_participacion:
  REGISTRADA, COMPLETADA, ABANDONADA, ANULADA

canal_solicitud:
  INTERNO, CORREO_UNIDAD_INVESTIGACION

estado_caso:
  RECIBIDO, ASIGNADO, EN_REVISION, CERRADO

estado_solicitud:
  REGISTRADA, EN_REVISION, OBSERVADA, APROBADA,
  DENEGADA, EMITIDA, CERRADA_SIN_EMISION

tipo_resolucion:
  EMITIR, NO_EMITIR, OBSERVAR
```

Notas:

- `canal_solicitud` quedó definido en DBML, pero el campo/canal fue retirado de `solicitud_certificado`; por tanto, el enum no se utiliza en las tablas actuales.
- `resolucion` de `revision_administrativa` es distinta del `estado` de `solicitud_certificado`. No se deben fusionar: la resolución registra la decisión del analista (`EMITIR`, `NO_EMITIR`, `OBSERVAR`), mientras que el estado representa el ciclo de vida de la solicitud.
- En conversaciones posteriores se indicó que Oracle se había ajustado para aceptar también el estado de proyecto `CREADO`, siguiendo el Excel. Ese valor **no aparece en el enum DBML anterior**. Hay que inspeccionar la definición real del `CHECK` en Oracle antes de declarar cuál es la lista definitiva.
- Los enums de DBML no se convierten en tipos ENUM de Oracle automáticamente; en Oracle suelen representarse con `VARCHAR2` y restricciones `CHECK`.

---

## 6. Implementación y entorno de pruebas

- Motor local: **Oracle Database XE 21c**, usando la imagen Docker `gvenzl/oracle-xe:21-slim`.
- El usuario trabaja en Linux.
- Administración de contenedores: Portainer.
- Cliente SQL: DBeaver.
- La universidad utiliza Oracle 19c; Oracle XE 21c es el entorno local de desarrollo. Antes de desplegar, verificar compatibilidad con Oracle 19c.
- El usuario confirmó que el contenedor y la conexión a Oracle funcionaban correctamente.
- Se preparó SQL para crear tablas y cargar datos simulados. El usuario confirmó que los INSERT corregidos para personas, proyectos, participaciones y funciones se ejecutaron correctamente.

### Datos de prueba conocidos

Los datos de ejemplo incluyen personas, proyectos, participantes y funciones como Director e Integrante. Se permitió utilizar identificadores ficticios para pruebas; estos registros no deben presentarse como datos institucionales reales.

El último estado comunicado sobre los datos iniciales fue aproximadamente:

- 10 personas.
- 10 proyectos.
- 7 participaciones.
- 7 registros de `participacion_funcion`.

En una etapa anterior se compartieron ejemplos de 5 personas y 5 proyectos, que luego pudieron ampliarse. No hay confirmación de que se hayan cargado datos en las demás tablas (`actividad_certificable`, `actividad_proyecto`, detalles de libros/publicaciones/grupos/redes, casos, solicitudes, revisiones y certificados). Verificar el estado real antes de asumirlo.

### Fuentes Excel revisadas

1. **Carga horaria planificación:** contiene, entre otras, columnas `PAO`, `TIPO PERSONAL`, `DEPARTAMENTO`, `CAMPUS`, `ID DOCENTE`, `CÉDULA`, `DOCENTE`, `ÁREA DE CONOCIMIENTO`, `NIVEL FORMACION`, `CODIGO`, `NRC`, `TIPO`, `INV`, `TOTAL`, `PROYECTO`, `PARTICIPACION`, `NOVEDAD`. En `PARTICIPACION` aparecen valores como «no tiene», «director», «integrante» o combinaciones. El significado de algunos campos numéricos todavía no está claro.
2. **Matriz Control Convocatorias:** contiene hojas como «general matrices» y «2026 sin financiamiento», con campos como convocatoria, nombre del proyecto, director, responsable y fechas. `Responsable` contiene nombres sin identificador personal. Los nombres de proyectos pueden ser similares, pero no necesariamente idénticos, a los de la carga horaria.

No asumir que estas hojas son el catálogo definitivo de entidades o reglas.

---

## 7. Restricciones: qué garantiza el modelo y qué falta comprobar

El DBML describe claves primarias, foráneas, `NOT NULL`, `UNIQUE`, índices y enums. Sin embargo, las notas del DBML **no implementan por sí mismas** reglas de negocio. Además, el esquema desplegado en Oracle puede diferir de la última versión de dbdiagram.

Puntos que requieren auditoría en Oracle:

1. **XOR de `participacion`:** verificar que exista un `CHECK` que exija exactamente uno entre `id_proyecto` e `id_actividad`.
2. **Caso obligatorio en solicitudes externas:** `id_caso` es nullable. El modelo no obliga por sí solo a que toda solicitud externa tenga caso ni a que una interna carezca de él. La condición depende del flujo o requiere diseño adicional.
3. **Categoría y tabla de detalle:** el esquema no garantiza automáticamente que una actividad `LIBRO` tenga una fila en `libro`, que una `PUBLICACION` tenga fila en `publicacion`, etc.; tampoco evita por sí solo detalles incompatibles de varias categorías. Evaluar validación de aplicación, triggers o una estrategia de restricciones.
4. **Solicitudes repetidas:** UNIQUE (`id_persona`, `id_participacion`) impide que una persona solicite más de una vez el certificado de la misma participación, incluso si la solicitud previa fue observada o cerrada. Confirmar si esa política es deseada.
5. **Revisiones múltiples:** `revision_administrativa` permite varias revisiones por solicitud. Puede ser útil como historial, pero falta definir cómo identificar la revisión vigente o final.
6. **Un certificado por solicitud:** UNIQUE (`id_solicitud`) en `certificado` permite como máximo un certificado por solicitud.
7. **Transiciones de estado:** las transiciones válidas y las condiciones para pasar a `APROBADA`, `EMITIDA`, `DENEGADA`, etc. no quedan garantizadas únicamente por las FK y `CHECK`.
8. **Emisión automática:** el esquema registra solicitudes y certificados, pero no implementa por sí solo la lógica de elegibilidad ni la emisión automática para personas activas.
9. **Compatibilidad:** comprobar tipos, sintaxis, restricciones y comportamiento en Oracle 19c si el sistema llegara a desplegarse allí.
10. **Estados reales de proyecto:** inspeccionar `USER_CONSTRAINTS` y `USER_CONS_COLUMNS` para conocer el `CHECK` desplegado, especialmente por la posible adición de `CREADO`.

Consultas de inspección útiles en Oracle:

```sql
-- Restricciones de las tablas del esquema actual
SELECT table_name, constraint_name, constraint_type, status
FROM user_constraints
ORDER BY table_name, constraint_name;

-- Definición de columnas involucradas en restricciones
SELECT constraint_name, table_name, column_name, position
FROM user_cons_columns
ORDER BY table_name, constraint_name, position;

-- Índices existentes
SELECT table_name, index_name, uniqueness
FROM user_indexes
ORDER BY table_name, index_name;
```

Interpretación básica de `constraint_type` en Oracle: `P` = primary key, `R` = foreign key, `U` = unique, `C` = check (incluye NOT NULL).

---

## 8. Decisiones de diseño que conviene poder defender ante el tutor

- **Entidad común `actividad_certificable`:** evita duplicar datos compartidos y permite tratar las actividades certificables de forma uniforme; las tablas de detalle guardan atributos propios de cada categoría.
- **Tabla puente `actividad_proyecto`:** refleja que una actividad puede vincularse a varios proyectos y un proyecto puede asociarse a varias actividades. También permite que algunas actividades no tengan proyecto.
- **`participacion` como vínculo de persona con proyecto o actividad:** representa quién participa y en qué; las funciones se separan en `participacion_funcion` porque una persona puede tener más de una función en una participación.
- **`caso_administrativo` separado de `solicitud_certificado`:** un caso de correo puede contener varias solicitudes, y cada una debe tener su propia evaluación y resultado.
- **Resolución separada del estado:** la decisión del analista y el estado de seguimiento son conceptos diferentes.
- **FK compuesta solicitud-participación:** evita registrar una solicitud a nombre de una persona que no sea titular de esa participación.
- **Certificado separado:** permite mantener trazabilidad de cada emisión sin guardar el archivo PDF.
- **Datos de participación confiables:** no se añadió una segunda verificación redundante si la fuente institucional ya valida esa información.

Al explicar el diseño, señalar honestamente qué reglas están implementadas en SQL, cuáles están solo previstas en el modelo y cuáles dependen de la aplicación o de validación institucional.

---

## 9. Pendientes prioritarios

### Prioridad alta — coherencia entre diseño y Oracle

1. Obtener/inspeccionar el DDL real de las 16 tablas y compararlo con el DBML vigente.
2. Verificar todas las PK, FK, UNIQUE, NOT NULL y CHECK en Oracle.
3. Confirmar/implementar el XOR de `participacion`.
4. Revisar el estado de proyecto `CREADO` y el resto de valores permitidos.
5. Verificar la integridad entre `actividad_certificable.categoria` y su tabla de detalle.
6. Decidir cómo reforzar la obligatoriedad de `id_caso` en solicitudes externas.
7. Revisar la política que impide solicitudes repetidas por persona y participación.

### Prioridad alta — reglas de negocio aún no cerradas

8. Confirmar institucionalmente los requisitos de cada categoría y si una publicación asociada a un proyecto en ejecución puede certificarse.
9. Determinar la fuente oficial para identificar personal activo y el flujo de emisión interna automática.
10. Confirmar cómo se identifican las participaciones abandonadas o anuladas.
11. Definir transiciones de estados y el tratamiento de solicitudes observadas/reintentadas.
12. Definir si varias revisiones por solicitud son necesarias y cómo se determina la resolución final.

### Prioridad media — completar pruebas

13. Cargar datos ficticios coherentes para actividades y sus detalles: libros, publicaciones, grupos y redes.
14. Cargar relaciones `actividad_proyecto` con casos de cero, uno y varios proyectos.
15. Probar participaciones de proyecto y de actividad, incluyendo roles múltiples.
16. Probar el flujo externo: un caso con varias solicitudes, asignación, revisión individual y emisión/no emisión.
17. Probar el flujo interno y la generación de un certificado independiente por cada actividad.
18. Preparar consultas SQL de demostración y explicar sus resultados al tutor.

---

## 10. Forma de trabajo recomendada para el siguiente chat

- Mantener como referencia el DBML **«Certificado Corregido» de 16 tablas**, a menos que el usuario proporcione uno más reciente.
- No asumir que el DBML es idéntico al DDL real de Oracle.
- Antes de generar cambios SQL, preguntar o explicar si afectan reglas de negocio, cardinalidades o integridad.
- Al revisar una regla, indicar si es confirmada, provisional o pendiente.
- No volver a aplicar la regla revocada de que todas las categorías requieren proyecto liquidado.
- No inventar datos institucionales. Para pruebas, usar datos ficticios y etiquetarlos como tales.
- Priorizar explicaciones claras, ejemplos y argumentos que el usuario pueda defender ante el tutor.
- El usuario prefiere entender la lógica antes de recibir grandes bloques de SQL.
- Cuando se propongan cambios al esquema, especificar: problema que resuelve, cambio propuesto, ventajas, desventajas, impacto en tablas existentes y cómo probarlo.

**Punto de partida sugerido:** auditar el esquema real de Oracle (tablas, columnas, constraints e índices), compararlo con el DBML de 16 tablas y elaborar una lista de diferencias antes de continuar agregando funcionalidades.

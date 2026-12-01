# Fase 3B — Portafolio visual de participaciones de investigación

**Estado:** diseño para revisión. **Destino previsto en el repositorio:** `docs/tesis/plan_fase_3b.md`.

**Decisión propuesta:** mantener `/certificados` como entrada del módulo. Quien tenga `VIEW_OWN_PARTICIPATIONS` verá una tabla paginada por el servidor; al elegir una fila, se abrirá su detalle en un diálogo sin perder la página ni los filtros. Una persona autenticada sin el permiso verá una explicación dentro del mismo layout, sin consultar el portafolio ni cerrar su sesión.

**Base del diseño.** Se revisaron `AGENTS.md`, `docs/tesis/{estado_actual,plan_fase_3a,cierre_fase_3a}.md`, el ADR-001, los records y controladores reales bajo `backend/.../core/{dto,controller}/research/` y el frontend descrito abajo. El cierre 3A registra 75 pruebas locales y cinco escenarios manuales satisfactorios con Oracle XE 21c; no acredita pruebas en Oracle 19c ni pruebas de esta futura pantalla. No se identificó ninguna incompatibilidad que requiera modificar el backend.

## 1. Diseño funcional de la pantalla

Título **«Mis participaciones de investigación»** y texto «Consulta tus participaciones registradas y los detalles de cada una». Bajo el título: filtros **Categoría** y **Estado de participación**, acción **Limpiar filtros**, tabla y paginador. Los filtros parten de «Todas las categorías» y «Todos los estados». Las opciones son vocabulario del contrato, no datos del docente. No presentar conteos por categoría: la API solo entrega el total de la consulta actual.

| Columna | Qué verá el docente |
|---|---|
| Nombre | Nombre registrado del proyecto directo o de la actividad. |
| Categoría | Proyecto, Libro, Publicación, Grupo o Red. Los valores enviados al backend mantienen su forma exacta. |
| Estado de participación | Estado registrado, distinto del estado del proyecto o del estado institucional del grupo/red. |
| Período | Inicio y fin identificables por separado. Si falta un extremo, «Inicio no registrado» o «Fin no registrado»; no inferir «vigente». |
| Funciones | Una etiqueta por elemento, respetando su texto y orden. Una coma dentro del nombre no separa funciones. Lista vacía: «Sin funciones registradas». |
| Acción | Botón «Ver detalle» con nombre accesible que incluya la participación. |

Cada fila representa un `participationId`. Dos reingresos al mismo grupo siguen siendo dos filas; varias funciones o proyectos asociados no añaden filas. Solo se ofrecen consultas: sin selección para emisión, botones de solicitud, estados inventados ni etiquetas de elegibilidad.

## 2. Estructura de componentes Angular

Conservar `AppRoutingModule` → `AppLayoutComponent` → carga diferida de `CertificadosModule`. Hoy este último solo declara `CertificatesWelcomeComponent`; los imports PrimeNG del `AppModule` no están disponibles automáticamente en el módulo diferido.

| Ubicación propuesta bajo `frontend/src/app/` | Responsabilidad |
|---|---|
| `modules/certificados/certificados-routing.module.ts` | En el hijo `path: ''`, sustituir la bienvenida por `PortfolioEntryComponent`. Breadcrumb hijo «Mi portafolio» bajo «Certificados». |
| `modules/certificados/pages/portfolio-entry/` | Elegir según el contexto del host entre portafolio, acceso no autorizado y función no disponible en el perfil. No obtiene datos de investigación. |
| `modules/certificados/pages/participation-portfolio/` | `ParticipationPortfolioComponent`: filtros, consulta de página, resultados, paginador, selección de ID y vuelta al listado. Mantiene el estado solo mientras vive la pantalla y para la sesión actual. |
| `modules/certificados/components/participation-detail/` | `ParticipationDetailComponent`: diálogo de lectura con carga, reintento, cabecera común y sección específica por categoría. Solo solicita el detalle seleccionado. |
| `modules/certificados/interfaces/participation-api.interface.ts` y `services/participation.service.ts` | Tipos HTTP y cliente de lectura. No reutilizar `CertificateDTO`, `CertificateStatus`, `CertificateService` ni la ruta antigua `/private/certificates`. |
| `core/service/auth.service.ts` y `layout/app.menu.component.ts` | El host conserva los permisos en memoria y actualiza la entrada del menú. El módulo consume el contexto; no importa el layout ni manipula la sesión de Spring. |

Usar `CommonModule`, formularios reactivos tipados, NgModules y SCSS como la plantilla. Eliminar la bienvenida provisional y reemplazar su prueba cuando deje de tener consumidores. No es necesario reescribir ni eliminar el CRUD de demostración inactivo. No crear un componente por campo ni cinco pantallas con la misma lógica.

## 3. Servicio HTTP y tipado TypeScript del contrato

`ParticipationService` expondrá `list(query): Observable<ParticipationPageResponseDTO>` y `detail(participationId): Observable<ParticipationDetailResponseDTO>`. Base: `${environment.appApiUrl}/private/me/participations` (`appApiUrl` local ya es `/api/v1.0`). Ambos usan `HttpClient.get` con `withCredentials: true` y el proxy actual de mismo origen. El detalle añade `/{participationId}` **sin query string**. El listado construye `HttpParams` exclusivamente con los parámetros de la sección 4. Estos `GET` no necesitan obtener ni enviar un token CSRF propio. No añadir cabeceras mock, `Authorization` manual, alias, roles, permisos, cédula ni `personId`.

**Especificación de tipos, sin cambiar la forma del JSON:** `Id` es `number` (los ID Oracle son `NUMBER(10,0)`); `LocalDateTimeText` es `string` ISO sin zona. `T | null` representa una propiedad presente cuyo valor puede ser nulo, no una propiedad opcional. `ParticipationCategory` es la unión literal `PROYECTO | LIBRO | PUBLICACION | GRUPO | RED`; `ParticipationStatus`, `REGISTRADA | COMPLETADA | ABANDONADA | ANULADA`. Los estados institucionales son textos del servidor.

| DTO | Propiedades y tipos |
|---|---|
| `ParticipationPageResponseDTO` | `items: ParticipationSummaryResponseDTO[]`; `page`, `size`, `totalElements`, `totalPages`: `number`. |
| Campos comunes de resumen y detalle | `participationId: Id`, `category: ParticipationCategory`, `name: string`, `participationStatus: ParticipationStatus`, `startDate`, `endDate`: `LocalDateTimeText \| null`. |
| Resumen | Comunes + `directProjectStatus: string \| null`, `functions: string[]`. |
| Detalle | Comunes + `observation: string \| null`, `functions: {name: string; description: string \| null}[]`, `directProject`, `activity`, `relatedProjects: RelatedProjectDTO[]`. **No** heredar el resumen completo: `functions` cambia de tipo y el detalle no tiene `directProjectStatus`. |
| Proyecto directo | `projectId: Id`, `code: string \| null`, `name`, `status`: `string`; `startDate`, `endDate`, `settlementDate`: `LocalDateTimeText \| null`; `statusObservation: string \| null`. |
| Proyecto vinculado | `projectId: Id`, `code: string \| null`, `name`, `status`: `string`; `linkObservation: string \| null`. |
| Actividad | `activityId: Id`, `name: string`, `description: string \| null`, `categoryDetails: ficha de su categoría \| null`. |

Modelar el detalle como unión discriminada por **`category` de la participación**. En `PROYECTO`, `directProject` contiene el objeto y `activity` es `null`; en las otras cuatro ramas, `directProject` es `null` y `activity` contiene la ficha común. Los tipos específicos se detallan en la sección 5. No inventar un discriminador dentro de `categoryDetails`. Mantener las colecciones como arreglos, incluso vacíos. Sin cache persistente ni `shareReplay` global para páginas o detalles privados.

## 4. Filtros, paginación y ordenamiento

| Parámetro | Regla de interfaz y traducción |
|---|---|
| `category`, `participationStatus` | Dos `p-dropdown` independientes. En «Todas/Todos», omitir el parámetro; no mandar `null`, cadena vacía, `ALL`, traducciones ni valores repetidos. Los filtros se combinan con `AND` en el servidor. |
| `page`, `size` | Estado inicial `page=0`, `size=20`. Propuesta de tamaños visibles: 10, 20 y 50; el backend acepta 1–100. En el evento lazy de `p-table`, `page = floor(first / rows)`; al renderizar, `first = page × size`, `totalRecords = totalElements`. |
| `sort` | Valor inicial `startDate,desc`. Orden único; permitir encabezados de Nombre (`name`) e Inicio del período (`startDate`), con `asc`/`desc`. El contrato también admite `participationId`, pero no se propone mostrar una columna técnica solo para ordenar por ella. No ordenar por categoría, estado, fin o funciones. |

Una sola fuente de estado normalizado y una sola suscripción de carga. Inicializar con **una** petición; no disparar una en el constructor y otra con `onLazyLoad`. El evento de tabla modifica página/orden; cambiar filtro, tamaño u orden reinicia a página 0 en una única transición. «Limpiar» borra ambos filtros de una vez. Ignorar eventos equivalentes, usar `switchMap` para descartar respuestas tardías y finalizar suscripciones al destruir la vista. Reintentar es una acción explícita que sí puede repetir la misma consulta.

No filtrar, ordenar, eliminar duplicados ni volver a paginar `items` en el navegador. Conservar el orden enviado por Oracle (fechas nulas al final y desempate por ID). Si una página queda fuera de rango con `totalElements > 0`, solicitar una sola vez la última página válida según `totalPages`; no confundirlo con una cartera vacía ni entrar en bucle. Cerrar el detalle conserva página, orden y filtros sin otra petición de lista.

## 5. Diseño del detalle por categoría

El diálogo reutiliza nombre, categoría, estado, período y observación **del detalle recibido**, no sustituye los datos ausentes por los de otro registro. Mostrar cada función con su descripción, si existe. El detalle se pide por un ID entero entre `1` y `9_999_999_999` obtenido de la fila. No precargar uno por cada fila.

| Categoría | Presentación y campos de la ficha |
|---|---|
| `PROYECTO` | Bloque **Proyecto de participación directa**: nombre, código, estado registrado, fechas de inicio/fin/liquidación y observación del estado. Separar fechas del proyecto de las fechas de participación. Sin sección de vínculos de actividad. |
| `LIBRO` | Actividad y descripción; ficha con `bookId: number`, `isbn`, `publisher`, `edition`, `language`: `string \| null`; `publicationDate: LocalDateTimeText \| null`. |
| `PUBLICACION` | `publicationId: number`; `doi`, `journal`, `quartile`, `issn`: `string \| null`; `publicationDate: LocalDateTimeText \| null`; `sjr`, `hIndex`: `number \| null`. No confundir cero con ausencia ni redondear SJR a entero. |
| `GRUPO` | `groupId: number`, `code`, `institutionalStatus`: `string \| null`. El nombre viene de la actividad. |
| `RED` | `networkId: number`, `scope`, `institutionalStatus`: `string \| null`. No deducir alcance ni estado. |

En las cuatro categorías de actividad, mostrar **Proyectos vinculados a la actividad**: un elemento por proyecto, con nombre, código, estado y `linkObservation`. Cero vínculos: «Sin proyectos vinculados». Un vínculo no acredita participación directa en ese proyecto.

`categoryDetails: null` → «No hay ficha específica registrada para esta actividad»; una ficha presente con atributos nulos sí se muestra, con «No registrado» en cada atributo ausente. Los ID técnicos identifican objetos, no necesitan ocupar espacio en la ficha. Presentar fechas en español conservando fecha y hora local hasta segundos en el detalle, sin añadir `Z` ni convertir a UTC o a la zona del navegador; un formateador de los componentes de la cadena evita desplazamientos. Renderizar las observaciones y descripciones como texto, con saltos de línea y ajuste de palabras; nunca como HTML de confianza.

## 6. Estados de carga, vacío y error

Lista y detalle tienen estados independientes. El diálogo puede cargar o reintentar sin bloquear la navegación de la lista una vez cerrado. Al seleccionar otra fila o cerrar, cancelar la lectura anterior; no mostrar el detalle anterior mientras llega el nuevo. `LoadingInterceptor` ya cuenta solicitudes mediante `SpinnerService`: conservar el indicador global, añadir texto accesible de estado en el panel correspondiente y evitar una segunda máscara de pantalla completa.

| Respuesta o situación | Conducta |
|---|---|
| `200`, lista vacía sin filtros | «No tienes participaciones registradas». No ofrecer crear datos. |
| `200`, lista vacía con filtros | «No hay participaciones que coincidan». Ofrecer «Limpiar filtros». No afirmar que el portafolio completo está vacío. |
| `401` de lista o detalle | Descartar todos los datos privados de esa sesión, cerrar el diálogo y llevar al login mediante el host, con aviso de sesión caducada. No invocar `DELETE /session` ni interpretar el fallo como falta de permiso. |
| `403`, incluso sin cuerpo | Retirar lista y detalle; mostrar acceso no autorizado dentro del layout. Mantener sesión, identidad y botón «Salir». La denegación del servidor prevalece aunque `/me` hubiera anunciado el permiso antes. |
| `404` del detalle | «Participación no disponible». Mismo mensaje para ID ajeno o inexistente. Permitir volver a la lista conservando el estado. Un `404` del **listado** es un error de endpoint/configuración, nunca una página sin resultados. |
| `503` o fallo de red (`status=0`, proxy `502/504`) | Mensaje específico de indisponibilidad o conexión y botón «Reintentar» sobre la misma consulta o ID. No cerrar sesión ni presentar un vacío exitoso. |
| `400` u otro error | Aviso de consulta inválida o error inesperado, sin traza ni detalles de Oracle. Para listado, ofrecer restablecer filtros y orden; sin reintentos automáticos en bucle. |

Decidir por **código HTTP**, no por mensajes del cuerpo. Al cambiar de identidad, salir o perder acceso, destruir datos y peticiones en curso. Una respuesta tardía de la sesión anterior, incluido un `401` o `403`, no debe alterar ni mostrar información en una sesión nueva.

## 7. Integración de permisos y rutas

**Hallazgo:** `MockMeResponse` ya declara `permissions: string[]`; `AuthService.applyMockContext()` conserva usuario y roles, pero hoy descarta `permissions`. `AuthGuard` espera `whenAuthReady()` y protege la sesión del layout, no la capacidad del módulo. `AppMenuComponent` se suscribe a `roles$`, pero siempre construye «Gestión de certificados». El login navega a `/certificados` también para analistas. El cambio necesario es de Angular, no del backend.

1. Extender el contexto del host con permisos en memoria (`permissions$` de solo lectura y consulta `hasPermission`). Tomarlos exclusivamente de `/private/me`, junto con la misma revisión de sesión usada para la identidad. Limpiarlos en `clearUser`, al expirar o al sustituir identidad; permiso ausente equivale a denegado. No derivarlos de `hasRole('DOCENTE')`, `mockUser`, claims, parámetros ni almacenamiento del navegador.
2. Mantener `AuthGuard` en el padre y `HashLocationStrategy`: acceso directo/recarga en `/#/certificados` comprueba la sesión antes de activar el hijo. La entrada del módulo reacciona al contexto ya confirmado, sin segundo guard que compita por otro `/me`. Solo instancia el componente que hace los `GET` si está en perfil mock, hay sesión y existe la capacidad. Antes de resolver el contexto no debe verse ni brevemente la tabla. En WSO2 la API de 3A no existe: mostrar «Portafolio no disponible en este entorno» sin llamarla ni activar WSO2 real.
3. La entrada sin permiso muestra «No tienes permiso para consultar el portafolio de investigación». No redirigir a `/login` ni a otra ruta que vuelva a `/certificados`. El menú se construye según el permiso, con una única entrada «Mi portafolio» y sin grupo vacío para quien no la tiene. Conservar perfil, topbar, breadcrumb y salida de SIGI.
4. En un `403` sobrevenido, notificar a la entrada/host para ocultar la capacidad de esta vista y el enlace en la sesión actual. No emitir logout ni reabrir automáticamente el portafolio con permisos obsoletos. Un reintento explícito puede volver a consultar `/me` antes de ofrecer acceso. En un `401`, usar una operación del host para invalidar el estado **local** de esa revisión y volver al login, sin modificar el protocolo del servidor. Mantener el tratamiento de errores de contexto durante el login/arranque propio de 2C; no convertir un fallo de carga de datos en un fallo de autenticación.

El backend 3A decide la autorización y filtra por titular en **cada** lectura. El módulo no acepta ID de persona ni intenta distinguir a quién pertenece una participación rechazada.

## 8. PrimeNG, estilos institucionales y accesibilidad

Usar PrimeNG **17.2.0**, PrimeFlex, PrimeIcons y SCSS ya presentes. Importar en `CertificadosModule` los módulos utilizados: `TableModule` (tabla lazy y paginador), `DropdownModule`, `ButtonModule`, `TagModule`, `DialogModule`, `MessageModule`, además de `CommonModule` y `ReactiveFormsModule`. Conservar la tarjeta `.card`, la tipografía y variables del tema (`--surface-card`, `--surface-border`, `--text-color-secondary`). No alterar `styles.scss`, el tema global, los logos ni el login para acomodar esta vista.

Etiquetas visibles asociadas a ambos selectores, encabezados de tabla semánticos, orden anunciado, foco visible y estados distinguibles por texto además del color. Diálogo modal con título accesible, cierre por botón/Escape y retorno del foco al botón de la fila. En móvil: filtros apilados, diálogo ajustado al ancho/alto disponible, lectura de texto largo sin desbordar y tabla desplazable dentro de su tarjeta. Mantener columnas y controles accesibles sin desplazar todo el layout. Emplear mensajes persistentes en la zona afectada; un toast fugaz no sustituye la explicación de acceso denegado.

## 9. Pruebas y criterios de aceptación

Pruebas **previstas**, no ejecutadas en esta fase de diseño. Usar Jasmine/Karma, `HttpTestingController` y pruebas de componentes/routing conforme a las pruebas existentes de 2C.

| Prueba | Criterio observable |
|---|---|
| Contrato HTTP | Únicamente los dos `GET` previstos con credenciales y parámetros permitidos; el detalle no hereda filtros. Sin ID de persona, cabeceras de identidad, llamadas al CRUD ni peticiones por cada fila. |
| Sesión y acceso | Recarga docente: esperar `/me`, mostrar tabla y cargar una sola página. Analista con `/me` `200` y solo `VIEW_OWN_CONTEXT`: layout/identidad visibles, mensaje de acceso, cero llamadas de investigación. Un rol docente sin permiso en un contexto simulado tampoco concede la pantalla. WSO2 no consulta estas rutas. |
| Revocación, expiración y concurrencia | `403` de lista **o** detalle sin cuerpo mantiene sesión, retira datos y menú. `401` lleva a login. Respuestas anteriores a cambio de alias, cierre, nuevo filtro o nueva selección no reaparecen. Ni roles ni permisos se escriben en `localStorage`. |
| Tabla remota | Estado inicial exacto; filtros separados y combinados, reinicio de página, tamaño, orden asc/desc, conteo filtrado, última página y fuera de rango. Una petición por transición efectiva. Dos períodos de un mismo destino permanecen separados por ID. |
| Cinco categorías y colecciones | Pruebas sintéticas del detalle para cada categoría: proyecto directo frente a varios vínculos, actividad sin proyecto, múltiples funciones (incluida una con coma), ficha ausente frente a ficha existente con nulos, fechas parciales, valores numéricos cero y SJR decimal. No hay controles de emisión. |
| Vacíos y errores | Vacío sin filtros distinto de vacío filtrado y de error. `404` neutral en detalle; `503`/red y reintento recuperan la consulta sin perder filtros ni sesión. `400` no provoca bucle. |
| Interacción y regresión | Teclado y foco del diálogo; móvil y escritorio sin pérdida de contenido. El cierre del detalle conserva página y filtros. Seguir pasando las pruebas de login, guard, layout y logout; sustituir el spec de bienvenida. Compilar `local` y `wso2` sin autenticación institucional real. |

Después de implementar: repetir en navegador con el proxy local y, con autorización de conexión, con Spring Boot y Oracle XE 21c. Registrar por separado los escenarios manuales realmente disponibles y los cubiertos solo con respuestas HTTP sintéticas. No crear filas para completar la demostración. El antecedente 3A de Paula (`/me` 200, API de portafolio 403) debe traducirse en una sesión visible y una pantalla informativa; no forzar llamadas denegadas desde la vista normal para demostrarlo.

## 10. Secuencia de implementación y decisiones pendientes

1. **Contrato y cliente:** trasladar los records Java al tipado TypeScript, construir parámetros permitidos y cerrar pruebas HTTP. Ninguna modificación de Oracle o Spring Boot.
2. **Contexto y entrada:** conservar permisos en memoria, sustituir la bienvenida por la entrada condicionada y adaptar el menú. Verificar primero el acceso directo docente, la sesión sin permiso y la recarga.
3. **Listado remoto:** filtros, orden, página, estados accesibles y cancelación de peticiones. Aceptar cuando haya una fila por ID y una sola lectura por cambio efectivo.
4. **Detalle:** diálogo bajo demanda, cinco ramas tipadas, ausencia de ficha y proyectos vinculados. Aceptar cuando volver al listado conserve el contexto de consulta.
5. **Verificación y cierre:** regresión de 2C, errores de 3A, compilaciones, revisión visual y validación manual autorizada. Documentar resultados nuevos sin atribuirlos a verificaciones anteriores.

**Para aprobar en la revisión:** diálogo sin URL propia (favorece volver a la misma página; una ficha enlazable sería otra decisión), tamaños visibles 10/20/50 y presentación del período breve en tabla con hora completa en detalle. No hay dependencia institucional de elegibilidad ni necesidad de datos de ensayo para comenzar el desarrollo una vez aprobado. La entrega de este documento no inicia la implementación.

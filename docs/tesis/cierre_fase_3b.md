# Cierre técnico — Fase 3B: portafolio visual de participaciones

**Estado:** el equipo comprobó el funcionamiento general del portafolio en el navegador con Angular, Spring Boot y Oracle XE 21c. Los ajustes de paginación, etiquetas de funciones y contraste del perfil se verificaron localmente y quedan para revisión visual en el entorno integrado. La referencia funcional es el [plan de la fase 3B](plan_fase_3b.md); la [validación de la fase 3A](cierre_fase_3a.md) corresponde al backend.

## 1. Arquitectura y navegación

El host mantiene el login de SIGI, sus logotipos, layout, navegación y `AuthGuard`. La entrada `/#/certificados` sigue cargando `CertificadosModule` de forma diferida y sustituye la bienvenida por `PortfolioEntryComponent`. La entrada selecciona la vista según el contexto del host: portafolio, acceso no autorizado o módulo no disponible en WSO2. El menú «Mi portafolio» aparece únicamente cuando corresponde.

`ParticipationPortfolioComponent` integra selectores PrimeNG, tabla lazy, paginador y estados de consulta. Muestra nombre, categoría, estado de participación, período resumido y las funciones registradas. Cada `participationId` es una fila. `ParticipationDetailComponent` abre un diálogo PrimeNG sin cambiar de URL; al cerrar, conserva los filtros, página y orden y devuelve el foco al botón de la fila.

El diálogo distingue la participación directa en un proyecto de los proyectos vinculados a una actividad. Tiene fichas para proyecto, libro, publicación, grupo y red, con mensajes diferentes para una ficha ausente y una ficha con campos nulos. El detalle presenta la fecha y hora local tal como llega de Oracle, sin conversiones de zona. Un fin nulo se muestra como no registrado. Las observaciones y descripciones se interpolan como texto. Los estilos de tabla y diálogo son locales al módulo y usan los colores y componentes de la plantilla.

### Ajustes de la revisión visual

- **Paginador:** Brave reprodujo el problema con las tres opciones `10`, `20` y `50` presentes en el DOM. PrimeNG abría el panel dentro de `.portfolio-table`, cuyo `overflow-x: auto` también produce `overflow-y: auto`; ese contenedor recortaba las opciones fuera de su borde. No se perdían opciones en el estado ni fallaba la emisión de la consulta. Se configuró `paginatorDropdownAppendTo="body"` para sacar el panel del contenedor y mantener el desplazamiento horizontal de la tabla. El valor inicial sigue siendo `20`; el contrato de paginación remota se conserva.
- **Funciones:** las etiquetas usan una variante neutra de SIGI con `--surface-100`, `--text-color` y `--surface-border`. El cambio de color se limita a la columna Funciones; los textos originales de la tabla y del detalle se conservan íntegros, incluidas las descripciones de prueba.
- **Perfil en la barra superior:** las reglas del perfil usaban `--text-color` y `--text-color-secondary` para superficies claras y sustituían el blanco de la barra verde. En modo claro con barra verde se usa el blanco de `--topbar-item-text-color` para nombre, roles, iconos de perfil y «Salir», sin cambiar `#198754`. El nombre conserva su tamaño mayor y su peso seminegrita. En móvil, un botón de perfil abre el panel de acciones de SIGI solo en esa combinación de tema; el modo oscuro conserva su presentación.

## 2. Contrato HTTP consumido

| Operación | Contrato |
|---|---|
| `GET /api/v1.0/private/me/participations` | `page` comienza en `0`; `size` es 10, 20 o 50, con 20 inicial. `sort` es un solo par; se ofrecen `startDate` y `name`, ambos en ascendente o descendente. Valor inicial: `startDate,desc`. |
| Filtros del listado | `category` admite `PROYECTO`, `LIBRO`, `PUBLICACION`, `GRUPO` y `RED`. `participationStatus` admite `REGISTRADA`, `COMPLETADA`, `ABANDONADA` y `ANULADA`. Cuando no se aplica un filtro, se omite el parámetro. |
| `GET /api/v1.0/private/me/participations/{participationId}` | Se emite al abrir el detalle, con el ID de la fila y sin parámetros de consulta. |

`ParticipationService` usa `HttpClient`, `HttpParams` y `withCredentials: true`. El origen y proxy de desarrollo son los existentes. Los tipos TypeScript reproducen los DTO de página, fila y detalle; este último distingue la ficha por `category`. El cliente no envía IDs de persona, alias, roles, permisos, cabeceras mock ni CSRF en estos `GET`. No usa el CRUD de certificados.

La tabla conserva `totalElements`, remite la paginación y el orden al servidor y no fabrica conteos por categoría. Los cambios de filtro, tamaño u orden reinician la página; los eventos equivalentes no generan otra petición. Se cancela una lectura anterior al cambiar la consulta o selección. Si el total disminuye y deja una página fuera de rango, se intenta recuperar una sola vez la última página válida.

## 3. Permisos, sesión y errores

- `AuthService` guarda en memoria los permisos devueltos por `/private/me`, asociados a una revisión de sesión. El rol informativo `DOCENTE` no habilita la vista por sí solo. No se guardan datos privados, roles ni permisos en `localStorage`.
- Un analista autenticado sin `VIEW_OWN_PARTICIPATIONS` conserva su sesión y ve el acceso no autorizado dentro del layout, sin solicitar lista ni detalle. WSO2 muestra que el portafolio no está disponible, sin consultar estos endpoints.
- Un `403` de lista o detalle retira los datos y la entrada de menú sin cerrar sesión. Un `401` invalida solo el estado local de la revisión afectada y el host redirige a `/login`. No se modifica el protocolo de login, cookies ni CSRF. Un resultado de una revisión anterior no puede retirar permisos o cerrar la sesión de otra identidad.
- Los estados vacíos con y sin filtros son distintos. El `404` de detalle se muestra como «Participación no disponible»; el `503` y los fallos de red presentan una explicación y permiten reintentar con el mismo ID o consulta. Los mensajes no reproducen el cuerpo del servidor.

Spring Boot conserva la autorización real y la titularidad de cada consulta.

## 4. Archivos del cambio

Rutas Angular relativas a `frontend/src/app/`.

| Área | Archivos |
|---|---|
| Host | `core/auth/auth.types.ts`, `core/service/auth.service.ts`, `core/service/auth.service.spec.ts`, `layout/app.menu.component.{ts,html}` y `layout/app.topbar.component.{ts,html,scss}` con su spec. |
| Módulo | `modules/certificados/certificados.module.ts` y `certificados-routing.module.ts`. Se retiraron `pages/certificates-welcome/certificates-welcome.component.ts` y su spec provisional. |
| Entrada y listado | `modules/certificados/pages/portfolio-entry/portfolio-entry.component.ts` y su spec; `pages/participation-portfolio/participation-portfolio.component.{ts,html,scss}` y su spec. |
| Detalle | `modules/certificados/components/participation-detail/participation-detail.component.{ts,html,scss}` y su spec. |
| Contrato y presentación | `modules/certificados/interfaces/participation-api.interface.ts`, `services/participation.service.ts` y su spec, `models/participation-display.ts` y `models/participation-error.ts`. |
| Documentación | Este informe y [el estado actual](estado_actual.md). |

## 5. Pruebas y compilaciones

Suite Angular ejecutada con Node `v20.20.2`, Karma/Jasmine y Brave Headless mediante el launcher `ChromeHeadless`: **49 pruebas aprobadas**, incluidas las regresiones visuales del paginador, las etiquetas de funciones y la barra superior. Incluye:

- Login, restauración de `/private/me`, logout y guard de 2C; autorización por permiso, analista sin acceso, rama WSO2 e invalidación local.
- Contrato de ambos `GET`, cancelación de consultas previas al cambiar filtros o identidad, filtros remotos, paginador y orden de PrimeNG, omisión de peticiones duplicadas y recuperación de una página fuera de rango.
- Control de acceso y respuestas `401`, `403`, `404` y `503` simuladas; diferencia entre red no disponible y lista vacía; ausencia de escrituras en almacenamiento local para el contexto.
- Las cinco fichas, nulos, funciones múltiples, proyectos vinculados, hora local, contenido como texto y conservación de filtros, orden, página y foco al cerrar el diálogo.
- Selector abierto con una lista corta: `10`, `20` y `50` están visibles e interactivos en cada apertura; `20 → 10 → 50 → 20` genera una sola petición de primera página con el tamaño elegido en cada paso. La prueba comprueba en el navegador que el panel se monta en `body` y que las tres opciones pueden recibir un clic.
- Etiquetas de funciones con los colores neutros del tema claro y oscuro, sin cambios en los textos. Se volvieron a ejecutar las pruebas del detalle con funciones múltiples y sus descripciones.
- Barra superior: contraste **4,53:1** en modo claro, medido en Brave a 1280 y 320 px con una API sintética. Antes del ajuste el nombre daba 3,40:1 y los roles 1,03:1. Se comprobó la visibilidad de «Salir» y de los iconos, y se compararon los estilos computados y la visibilidad en modo oscuro con la compilación anterior.

| Configuración | Resultado |
|---|---|
| `ng build --configuration local` | Aprobada. |
| `ng build --configuration wso2` | Aprobada; sin activar autenticación WSO2. |

Las compilaciones mantienen la advertencia no bloqueante preexistente de `fast-sha256` (CommonJS), dependencia del adaptador OAuth. No se añadieron dependencias.

**Recorrido adicional en navegador:** Brave con Angular y su proxy, contra una API sintética en loopback, confirmó ingreso como docente, una sola petición inicial, filtro enviado al servidor, detalle con fecha-hora y proyecto vinculado, retorno del foco sin recargar el listado, restauración de la sesión y cierre. Después, el analista conservó su sesión y no hizo peticiones al portafolio. El navegador no dejó datos en `localStorage`. Este recorrido no usó Spring Boot ni Oracle.

## 6. Ejecución local

Con Node 20, desde `frontend/`:

```bash
npm ci
npm start -- --configuration local
npm test -- --watch=false --browsers=ChromeHeadless
npm run build -- --configuration local
npm run build -- --configuration wso2
```

Abrir `http://127.0.0.1:4200/#/login` con el backend local en `http://127.0.0.1:8080`; el proxy existente reenvía `/api/v1.0`. Para repetir la integración cuando se autorice la conexión real, usar el perfil `mock` y `TESIS_APP_RO` con la configuración externa descrita en [el cierre 3A](cierre_fase_3a.md#procedimiento-para-repetir-el-ensayo-previa-autorización). Comprobar con un docente autorizado el listado, filtros, página y detalle; con un analista, comprobar el acceso no autorizado dentro de SIGI y que no se emiten peticiones de investigación. `CHROME_BIN` puede seleccionar el ejecutable compatible con Chromium para Karma.

## 7. Riesgos y limitaciones

- La revisión manual del equipo con Oracle XE 21c precedió a los ajustes visuales. Para verificar esta corrección se usaron pruebas de navegador con respuestas sintéticas; no se inició Spring Boot ni se ejecutaron migraciones, scripts de ensayo o conexiones a Oracle en esta iteración.
- La API de listado usa paginación por desplazamiento; cambios concurrentes de los datos pueden desplazar filas entre lecturas. El frontend no deduce conteos para otras categorías.
- El diálogo no tiene URL propia. Una recarga restaura identidad y lista en el estado inicial, no el diálogo ni la consulta anterior.

## 8. Resumen de Git

La rama `feat/portafolio-investigacion` contiene, para 3B, 11 archivos rastreados modificados, 2 bajas de la bienvenida provisional y 17 archivos nuevos sin rastrear. El resto del estado incluye documentación preexistente, entre ella las copias del plan. No se incorporaron credenciales ni se prepararon cambios para commit. Backend, Oracle y configuración del proxy no se modificaron.

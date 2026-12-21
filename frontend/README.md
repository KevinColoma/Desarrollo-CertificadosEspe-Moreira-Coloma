# SIGI Certificados - Frontend

Angular 17 host and `modules/certificados` feature module.

## Campana de notificaciones internas — H2 sintético

El build `synthetic-pdf` integra `NotificationBellModule` junto al cambio de tema.
Director: pendientes de firma reales, que desaparecen al confirmar. Analista:
firmas confirmadas de sus casos, con **Abrir caso** y **Marcar como leído**.
Una única consulta cada 15 s por sesión, con limpieza/cancelación al salir.
No se modifican permisos, generación PDF, firma ni otros flujos.

[Guía de demostración, API, pruebas y lista de archivos](../docs/tesis/notificaciones_h2.md).

Phase 2C uses the local Spring Boot mock session. See the
[Phase 2C report](../docs/tesis/cierre_fase_2c.md) for backend setup and the
manual verification procedure.

## Commands

With Node.js 20, from `frontend/`:

```bash
npm ci
npm start
npm run build
npm test -- --watch=false --browsers=ChromeHeadless
```

Open `http://127.0.0.1:4200/#/login` with the backend's mock profile running on
the same machine. The Angular development server binds to `127.0.0.1` and
forwards `/api/v1.0` to `http://127.0.0.1:8080` through `proxy.conf.json`,
preserving the browser's host. Keep both servers on loopback. Set `CHROME_BIN`
if the Chromium-compatible browser used for Karma is not detected.

## Corrección visual puntual — 2026-12-07

Se reutiliza `transition-property: none` de los filtros del portafolio en
`app-menu-item.component.scss` (enlace e icono) y `styles.scss`
(`.p-paginator .p-dropdown`). No cambia colores, foco, navegación, paginación
ni la animación de despliegue del submenú.

Verificación acotada: 20 comprobaciones de cambio claro/oscuro en navegador
con Docente Uno, Docente Dos, Director administrativo y Analista Uno;
despliegue del menú y apertura del selector conservados. Las 11 pruebas de
menú/portafolio tienen aserciones satisfactorias (Karma necesitó cierre
asistido). Sin pruebas generales, escrituras de negocio ni reinicios.

## Checkboxes compartidos — 2026-12-13

`styles.scss` aplica el mismo `transition-property: none` a
`.p-checkbox .p-checkbox-box` y su `.p-checkbox-icon`. Conserva los colores,
el foco y los estados PrimeNG, también donde se reutilice este marcado.

Verificación focalizada: **4 pruebas satisfactorias** en
`grouped-selection.component.spec.ts`. Se cargan los temas reales claro/oscuro,
se muestrean 12 frames por cambio y se comprueban casillas marcadas/desmarcadas,
deshabilitadas, foco visible y selección múltiple por clic. Karma requirió
cierre asistido tras `TOTAL: 4 SUCCESS` (no salida nativa 0);
log: `/tmp/opencode/sigi-checkbox-theme-karma-final.log`.
Sin cambios fuera del frontend, conexiones backend ni reinicios de servicios.

## Sidebar completo — 2026-12-13

Causa medida: `--menu-bg` cambiaba inmediatamente con la clase claro/oscuro,
mientras el borde y las superficies esperaban la carga asincrónica del tema.
El fondo del sidebar ya tenía únicamente transición de `transform`; desactivar
esa transición no corregía el desfase y quitaría la animación responsive.

Cambio de ejecución: una vinculación de `background` en
`src/app/layout/app.sidebar.component.html`. Cuando menú y esquema están
sincronizados, usa `--surface-overlay`, con los mismos colores (#ffffff y
#2a323d), para actualizar fondo y borde desde la misma hoja cargada. Cuando se
elige un tema de menú independiente, conserva `--menu-bg` original.
Sin ocultar el sidebar, temporizadores de corrección ni cambios de geometría.

Prueba focalizada reproducible, desde la raíz:

```bash
node frontend/scripts/sidebar-theme-check.mjs --baseline
node frontend/scripts/sidebar-theme-check.mjs --expect-fixed
```

El script arranca Angular y Brave propios en puertos temporales e intercepta
toda la API con respuestas ficticias: no conecta backend/H2/Oracle ni usa o
reinicia servicios manuales. `--baseline` reproduce el fondo original solamente
en el DOM del navegador de prueba; no revierte archivos. Retrasa 150 ms la
carga CSS para comprobar el caso de caché fría.

Resultado: **12 casos antes y 12 después**, Docente Uno/Analista Uno/Director,
escritorio 1365×1000 y móvil 390×844, claro ↔ oscuro. Antes: 9–35 frames fuera
de fase; después: **0**, sin interpolaciones de color, movimientos inesperados
ni pérdida de cobertura en el área vacía. Se comprueban también navegación,
animación `transform` al abrir/cerrar y menú oscuro independiente.
Ambos comandos terminaron con salida 0; sin suites generales.
Evidencias: `/tmp/opencode/sigi-sidebar-theme-FFIS6T/` (fondo anterior) y
`/tmp/opencode/sigi-sidebar-theme-CLXYuZ/` (corregido), con frames y capturas.

## Cierre de UI/UX — 2026-12-13

Cinco ajustes exclusivamente frontend:

1. **Perfil:** el resumen usaba `strong` y `small` inline, sin separación.
   `.profile-summary` ahora tiene columna, espaciado y alias secundario,
   usando los tokens del menú y sin transiciones de color nuevas.
2. **Diálogos:** PrimeNG usaba 150 ms. La directiva compartida
   `SmoothDialogDirective` aplica 240 ms con la misma curva y la API pública
   `transitionOptions`, en el host y en Certificados. PrimeNG utiliza esta
   opción para apertura y cierre; se conservan efecto, foco, `onHide`,
   bloqueos y prevención de reapertura. Con movimiento reducido se usa 0 ms.
3. **Footer:** al emitir `loading`, la tabla recibía `[]` y colapsaba su altura.
   Se conservan las últimas filas durante la carga con el indicador PrimeNG.
   El resultado nuevo se aplica al llegar; se limpia la memoria al cambiar
   contexto y ante denegación. No se fija el footer ni una altura artificial.
   La altura puede cambiar legítimamente al recibir otra cantidad de filas,
   pero no hay colapso intermedio.
4. **Regreso general:** una cabecera del módulo contiene un único «Volver».
   Detalle de caso → bandeja si tiene permiso; gestión → `/certificados`.
   En la entrada no se muestra regreso. Las tarjetas de entrada ofrecen
   únicamente destinos permitidos para cada rol, incluso con capacidades
   parciales; no hay redirección indiscriminada ni dependencia del historial.
   Se elimina el botón de regreso duplicado del detalle administrativo.
   Un guard compartido protege salidas por «Volver», menú, router o historial:
   confirma datos sucios y bloquea operaciones en curso/respuestas inciertas.
   Recepción, revisión y aclaración registran sus cambios; firma, cierre y
   generación registran operaciones pendientes. Cerrar un editor sucio también
   pide confirmación. La caducidad/cierre de sesión conserva su salida a login.
   La confirmación de descarte es nativa del navegador; `beforeunload` depende
   de las restricciones de interacción de cada navegador.
5. **Mensajes de revisión:** se reemplazan cajas neutras por `p-message`
   informativo, advertencia, éxito o error, con iconos y texto. El motivo
   obligatorio de OBSERVAR/NO_EMITIR se explica después de intentar confirmar,
   no prematuramente. Se conservan las condiciones de validación y envío.

### Verificación

- **126 aserciones Angular satisfactorias**, únicamente pruebas focalizadas de
  navegación, directiva de diálogo, portafolio/selección, entrada, recepción,
  casos, director, revisión y aclaración.
- Entre ellas, **20 casos de rutas reales lazy**: entrada y cinco rutas
  principales/detalle por cada uno de los tres roles (18), conservación de
  formulario al cancelar salida y bloqueo durante operaciones.
- Karma informó `TOTAL: 126 SUCCESS`; como en verificaciones anteriores,
  necesitó cierre asistido del grupo propio (salida supervisada 124, proceso -15).
  Log: `/tmp/opencode/sigi-final-ux-karma.log`.
- Build `npm run build -- --configuration=synthetic-pdf` correcto.
  Permanece la advertencia CommonJS heredada de `fast-sha256`.
- Brave y Angular propios, **sin backend** y con API interceptada:
  12 regresiones de tema/sidebar (tres roles, escritorio/móvil y dos temas)
  y 16 verificaciones adicionales: seis de perfil/diálogo, seis de tamaño de
  tabla/footer, dos de mensajes y dos confirmaciones de descarte canceladas.
  Cierres medidos de aproximadamente 247–270 ms; separación nombre/alias
  de unos 4,9 px. Sin frames de desfase del sidebar.
  Footer medido durante respuestas retrasadas: ningún colapso por debajo de
  las alturas inicial/final. Advertencia e información con iconos, y éxito
  verificadas visualmente en ambos temas.
- Evidencia final: `/tmp/opencode/sigi-sidebar-theme-hKJqku/`.
  El intento previo `sigi-sidebar-theme-6SssOt` detectó una espera incorrecta
  del script tras recarga; se corrigió esperando el evento de carga, no
  modificando el comportamiento de la aplicación para la prueba.

Desde la raíz, para el recorrido visual propio:

```bash
node frontend/scripts/sidebar-theme-check.mjs --expect-fixed --final-ux
```

No se usan ni reinician servicios del usuario; el script cierra solo sus
procesos. No hay backend, H2, Oracle, PDF, GitHub, nuevas dependencias o suites generales.

### Archivos de este cierre

Rutas relativas a `frontend/`:

```text
src/assets/layout/styles/layout/_menuprofile.scss
src/app/layout/app.layout.module.ts
src/app/shared/ui/smooth-dialog.directive.ts
src/app/shared/ui/smooth-dialog.directive.spec.ts
src/app/modules/certificados/certificados.module.ts
src/app/modules/certificados/certificados-routing.module.ts
src/app/modules/certificados/components/module-navigation/module-navigation.component.ts
src/app/modules/certificados/components/module-navigation/module-navigation.component.spec.ts
src/app/modules/certificados/components/module-navigation/navigation-state.ts
src/app/modules/certificados/components/module-navigation/navigation-state.spec.ts
src/app/modules/certificados/pages/portfolio-entry/portfolio-entry.component.ts
src/app/modules/certificados/pages/participation-portfolio/participation-portfolio.component.ts
src/app/modules/certificados/pages/participation-portfolio/participation-portfolio.component.html
src/app/modules/certificados/pages/participation-portfolio/participation-portfolio.component.spec.ts
src/app/modules/certificados/pages/reception/reception.component.html
src/app/modules/certificados/pages/reception/reception.component.spec.ts
src/app/modules/certificados/pages/administrative-cases/administrative-cases.component.html
src/app/modules/certificados/pages/director-demo/director-demo.component.html
src/app/modules/certificados/pages/director-demo/director-demo.component.spec.ts
src/app/modules/certificados/components/external-request-review/external-request-review.component.ts
src/app/modules/certificados/components/external-request-review/external-request-review.component.html
src/app/modules/certificados/components/external-request-review/external-request-review.component.spec.ts
src/app/modules/certificados/components/external-clarification/external-clarification.component.ts
src/app/modules/certificados/components/external-clarification/external-clarification.component.html
src/app/modules/certificados/components/external-clarification/external-clarification.component.spec.ts
scripts/sidebar-theme-check.mjs
README.md
```

## Cabecera de regreso, perfil y topbar — 2026-12-13

Ajustes compartidos exclusivamente de presentación:

- **Regreso:** botón y etiqueta estaban alineados por línea base. La cabecera
  usa ahora `flex`, centrado vertical y separación explícita, con ajuste de
  línea en espacios pequeños. No cambia `back()`, destinos, permisos ni guardas.
- **Perfil desplegado:** se retiran únicamente las transiciones de fondo/sombra
  de sus botones. Cuando menú y esquema coinciden, fondo y tokens de texto,
  alias, hover y borde siguen la hoja del tema cargada, no la clase anticipada.
  Conserva exactamente los colores del menú y su configuración independiente,
  la separación nombre/alias, el giro del indicador y la animación Angular.
- **Identidad superior:** nombre, rol, iconos y «Salir» no interpolan colores.
  En la topbar verde, `light-dark()` selecciona la paleta existente según el
  `color-scheme` de la hoja cargada, evitando el texto oscuro transitorio.
  Se conservan controles responsive, foco, ripple y cierre de sesión.

### Verificación focalizada

```bash
node frontend/scripts/sidebar-theme-check.mjs --expect-fixed --chrome-ui
```

- **12 cambios reales de tema**: tres roles, escritorio/móvil y claro ↔ oscuro.
  El script realiza clics Angular y espera la hoja y el `color-scheme` aplicados;
  exige observar ambas superficies. Corrige una espera fija anterior que podía
  aceptar capturas antes de finalizar la carga CSS. Para aislar el color en
  móvil, solo en el navegador de prueba evita que el clic cierre el drawer.
- **15 comprobaciones adicionales:** cabecera/perfil/topbar en los 12 casos
  y cierre animado del perfil en los tres roles (aprox. 398–423 ms).
  Diferencia entre centros de botón/etiqueta menor de 0,01 px, separación de
  7 px y un único regreso; en la entrada del docente no aparece.
- Muestreo por frame con CSS retrasado: sin transiciones de color/sombra,
  ni desfase de fondo o texto en perfil/topbar; movimiento del sidebar
  y menú oscuro independiente conservados. Capturas claro/oscuro revisadas.
  Evidencias válidas de este ajuste: `/tmp/opencode/sigi-sidebar-theme-eh16Go/`.
- **27 pruebas Angular satisfactorias** de topbar y navegación/guardas.
  Incluyen rutas reales lazy por rol, alineación, colores antes/después de
  cargar el tema, bloqueo de salida y cierre de sesión.
  Karma informó `TOTAL: 27 SUCCESS`, con cierre asistido del grupo propio
  (salida supervisada 124, proceso -15, no salida nativa 0).
  Log: `/tmp/opencode/sigi-header-ui-karma.log`.
- Build `npm run build -- --configuration=synthetic-pdf` correcto;
  permanece la advertencia CommonJS heredada de `fast-sha256`.

Archivos de este ajuste, relativos a `frontend/`:

```text
src/app/modules/certificados/components/module-navigation/module-navigation.component.ts
src/app/modules/certificados/components/module-navigation/module-navigation.component.spec.ts
src/app/layout/app.menuprofile.component.html
src/assets/layout/styles/layout/_menuprofile.scss
src/app/layout/app.topbar.component.scss
src/app/layout/app.topbar.component.spec.ts
scripts/sidebar-theme-check.mjs
README.md
```

Sin cambios de backend, H2, Oracle, PDF, copia independiente, GitHub ni servicios
del usuario. Sin suites generales, dependencias nuevas ni commits.
La sincronización utiliza `light-dark()`, verificada en Brave/Chromium 159;
si se requieren navegadores antiguos sin esa función, queda pendiente validar
su compatibilidad.

## Dashboard del director — H2 sintético, 2026-12-13

Cambio localizado del panel **Resumen de investigación**, sin modificar las
tres tarjetas ni su cálculo backend. Se conserva `JdbcDirectorDemoRepository`:
total de todos los proyectos, finalizados CERRADO/LIQUIDADO, en ejecución
EN_EJECUCION. EN_CIERRE solo contribuye al total.

El fixture `requests/director-demo-fixture.sql`, cargado únicamente por el
ensamblaje H2 `syntheticPdfDemo`, conserva seis proyectos adicionales
(8811–8815 y 8817) y sus adscripciones. Se retiran del fixture solo 8810/8816,
sin ejecutar borrados sobre bases activas. Los proyectos 8801/8802, participaciones, actividades,
solicitudes y certificados anteriores permanecen intactos. No se crean nuevas
participaciones ni vínculos con actividades para los proyectos del dashboard.

| Departamento | EN_EJECUCION | EN_CIERRE | CERRADO | LIQUIDADO | Total | Porcentaje |
|---|---:|---:|---:|---:|---:|---:|
| Computación | 2 | 0 | 0 | 0 | 2 | 25 % |
| Mecánica | 1 | 0 | 1 | 0 | 2 | 25 % |
| Eléctrica | 1 | 0 | 1 | 0 | 2 | 25 % |
| Seguridad | 0 | 0 | 0 | 1 | 1 | 12,5 % |
| Exactas | 0 | 0 | 0 | 1 | 1 | 12,5 % |
| **Total** | **4** | **0** | **2** | **2** | **8** | **100 %** |

KPI: **8 total / 4 finalizados / 4 en ejecución**, sin cuarto indicador.
El último ajuste cambia solo `estado` de 8811, de EN_CIERRE a EN_EJECUCION;
fechas, observación, IDs y relaciones se conservan. Una fecha fin registrada
no determina el estado ni impide que el proyecto figure en ejecución.
La prueba de fechas mantiene el orden cronológico y la ausencia de liquidación
en proyectos en ejecución, sin exigir que su fecha fin sea nula.
La dona SVG usa arcos continuos y cinco colores estables; su leyenda muestra
nombre, cantidad y porcentaje, calculado desde los conteos de la respuesta.
Incluye descripción accesible y títulos por segmento. En móvil se apila la
leyenda debajo, sin desbordamiento horizontal. Los textos siguen los tokens
del tema cargado; trazado y colores no tienen transiciones. No añade librerías,
servicios ni suscripciones de tema.

### Verificación focalizada

- **4 pruebas backend aprobadas** con Java 17/H2 propios: tres del fixture
  y una HTTP del dashboard del director.
  Verifican IDs/cantidades, distribución, coherencia de fechas/estados,
  KPI dinámicos y EN_CIERRE. La comparación antes/después incluye filas
  completas de proyectos anteriores, participaciones/funciones/vínculos,
  solicitudes, certificados, casos, revisiones y un snapshot histórico con
  sus elementos. Las regresiones PDF aprobadas en la entrega de diez proyectos
  no se repiten: esta reducción solo retira dos proyectos sin vínculos.
- **11 pruebas Angular satisfactorias**, solo componente del director:
  KPI recibidos (también con cifras distintas de 8), cinco proporciones y
  offsets, leyenda, caso vacío y pruebas existentes de firma/permisos.
  `TOTAL: 11 SUCCESS`; Karma requirió cierre asistido de su grupo propio
  (salida supervisada 124, proceso -15; no salida nativa 0).
  Log del ajuste 8/4/4: `/tmp/opencode/sigi-dashboard-844-karma.log`.
- **Cuatro casos visuales reales de la reducción anterior (8/4/3)** con H2, Angular y Brave propios en puertos
  efímeros: 1365×1000 y 390×844, claro ↔ oscuro, CSS retrasado 150 ms.
  Se muestrean ambos temas realmente aplicados: sin cambios de geometría,
  colores de segmentos, porcentajes ni nodos al cambiar tema; texto central
  sincronizado y sin interpolaciones. Leyenda completa, suma 100 % y ausencia
  de desbordamiento verificadas. Capturas de los cuatro casos revisadas.
  El recorrido focalizado no emite certificados ni muta sus datos.
  Evidencia actual: `/tmp/opencode/sigi-tutor2-browser-wCSeri/`.
  No se repite este recorrido para el ajuste 8/4/4: dona, porcentajes y estilos
  no cambian; solo se actualizan sus expectativas para futuras ejecuciones.
- Compilación Java y pruebas Gradle: `BUILD SUCCESSFUL`.
  No se modifica código runtime del dashboard, estilos ni dependencias.
  La compilación Angular se verifica en las pruebas del componente;
  no se repite el build completo aprobado en la entrega anterior.

Desde la raíz, para repetir solo el dashboard:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 node frontend/scripts/tutor-feedback-browser-check.mjs --dashboard-only
```

Pruebas backend, desde `backend/`, con Java 17:

```bash
bash ./gradlew --offline --no-daemon test \
  --tests '*DirectorDashboardFixtureTest' \
  --tests '*DirectorDemoHttpTest.dashboardCountsStoredStatesOnceAndKeepsUnassignedDepartmentsVisible'
```

### Archivos de este ajuste

Rutas relativas a la raíz del proyecto:

```text
backend/src/test/resources/requests/director-demo-fixture.sql
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/DirectorDashboardFixtureTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/DirectorDemoHttpTest.java
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.spec.ts
frontend/scripts/tutor-feedback-browser-check.mjs
frontend/README.md
docs/GUIA_DEMO_H2.md
docs/tesis/estado_actual.md
```

El recorrido anterior completo del tutor conserva su comportamiento; solo
actualiza su expectativa del dashboard de 8/4/3 a 8/4/4. No se ejecutó como
suite general en esta tarea. No hay cambios de Oracle/DBML/scripts
institucionales, generación PDF, firmas, revisiones, permisos, copia H2 compartida,
GitHub ni servicios del usuario. Sin commits.

**Activación pendiente:** H2 es en memoria y carga los fixtures al arrancar.
Los servicios ya abiertos no se han reiniciado ni actualizado en caliente;
mostrarán los ocho proyectos cuando el usuario inicie de nuevo el laboratorio.

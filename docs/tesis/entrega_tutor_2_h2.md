# Tutor — entrega 2/2: externo, dirección y modales H2

Fecha: 2026-12-13. Proyecto: **original `sigi-certificados`**.
Alcance exclusivo: `syntheticPdfDemo` / Angular `synthetic-pdf`, datos ficticios.

## Limpieza visual posterior — modal y etiquetas de estados

2026-12-13. Dos cambios de presentación:

- Se elimina exclusivamente el mensaje de advertencia indicado del modal de
  firma del director. Botones, confirmación, recibo técnico, permisos y
  validaciones permanecen iguales. Los avisos de demostración del PDF se mantienen.
- El formateador compartido por v5 y la variante externa devuelve solo la
  etiqueta existente: «En ejecución», «Cerrado», «Liquidado», «En cierre», etc.,
  sin añadir el código entre paréntesis. Aplica a proyectos directos y vinculados.
  Sin cambios SQL, valores almacenados, plantillas, motor, flujo o dashboard.
- Los snapshots internos ya emitidos son históricos e inmutables: no se
  reescriben. La nueva presentación se usa al renderizar contenido nuevo;
  los reintentos de certificados anteriores conservan su snapshot.

Pruebas focalizadas: **26 backend aprobadas** (12 de contenido PDF externo,
10 de render v5 y 4 de generación agrupada: proyecto, actividades, mezcla y
snapshot/reintento), **9 Angular satisfactorias** del componente del director,
incluida ausencia del aviso, botones, confirmación, doble clic y permisos.
Karma informó `TOTAL: 9 SUCCESS` pero requirió cierre asistido del grupo propio
tras 80 s (salida supervisada 124, proceso -15); log en
`/tmp/opencode/sigi-visual-labels-karma.log`. Sin suites generales ni servicios
del usuario reiniciados.

Archivos modificados exclusivamente en este ajuste:

```text
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.html
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.spec.ts
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificatePreviewRenderer.java
backend/src/test/java/ec/edu/espe/sigi/certificates/core/service/certificates/GroupedCertificateRendererTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/ExternalCertificatePdfContentTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/GroupedCertificateHttpTest.java
docs/tesis/estado_actual.md
docs/tesis/entrega_tutor_2_h2.md
```

## Ajuste posterior — estado del proyecto en el PDF externo

2026-12-13. Cambio localizado exclusivamente en la composición PDF externa:

- El lector JDBC ya obtenía `PROYECTO_INVESTIGACION.estado`, tanto del proyecto
  directo como de los vinculados. No se modifican consultas ni persistencia.
- `renderExternal` usa el HTML v4 aprobado sin modificarlo, con identificador
  de variante `research-demo-v4-external-state-v1`, y amplía únicamente el texto
  de detalles. Ejemplo: **Estado del proyecto: Cerrado (CERRADO)**.
- Comparte con v5 exactamente el resumen de proyectos y las etiquetas de estado.
  Una actividad sin vínculos indica «Sin proyectos vinculados»; estado ausente,
  «No registrado». Nunca se deduce liquidación/cierre desde fechas.
- `generateExternal` reutiliza el mismo motor, recursos, límites y validación PDF.
  Solo la fábrica de PDF externo del host H2 selecciona esta variante.
  El render interno v4 y la plantilla agrupada v5 permanecen intactos.
- Sin cambios al flujo analista → director → analista, firma simulada, permisos,
  frontend, Oracle, DBML, copia independiente o GitHub. No se reinician servicios.

Validación final: **48 pruebas aprobadas, Gradle nativo 0**, únicamente:

| Pruebas | Casos |
|---|---:|
| ExternalCertificatePdfContentTest | 12 |
| GroupedCertificateRendererTest | 10 |
| CertificateDemoLayoutTest | 15 |
| CertificatePdfGeneratorTest | 8 |
| GroupedCertificateHttpTest: proyecto, actividades vinculadas y mezcla | 3 |

Los nuevos casos leen desde H2 y usan la misma fábrica del host externo:
ocho estados reales, fechas deliberadamente contradictorias, estado ausente,
actividad con cero/dos proyectos y comparación exacta con el HTML v4 original
salvo los detalles añadidos. Se comprueban contenido PDF, una página y aviso
no oficial; regresión interna v4/v5 y PDF agrupado incluidos.

Desde `backend/`, con JDK 17:

```bash
bash ./gradlew --offline --no-daemon test \
  --tests '*ExternalCertificatePdfContentTest' \
  --tests '*GroupedCertificateRendererTest' \
  --tests '*CertificateDemoLayoutTest' \
  --tests '*CertificatePdfGeneratorTest' \
  --tests '*GroupedCertificateHttpTest.directlyGeneratesOneClosedProjectWithoutRequestOrInventedSettlement' \
  --tests '*GroupedCertificateHttpTest.includesSeveralActivitiesAndBothActualRelatedProjectsInOneDocument' \
  --tests '*GroupedCertificateHttpTest.generatesSinglePdfForMixedSelectionAndReusesItInAnyOrderAfterRelogin'
```

Archivos de este ajuste:

```text
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificatePreviewRenderer.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/certificates/CertificatePdfGenerator.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoHost.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/ExternalCertificatePdfContentTest.java (nuevo)
docs/tesis/estado_actual.md
docs/tesis/entrega_tutor_2_h2.md
```

El resto del informe describe la entrega 2 original y su validación anterior.

## Resultado y decisiones

### Un único recorrido externo reutilizado

1. `analista-uno` o `analista-dos` registra manualmente el correo en el formulario
   existente. La transacción crea caso, solicitudes, recibo de reintento y
   asociación al **mismo analista de la sesión**, nunca elegido por el cliente.
   Estado inicial ASIGNADO; `id_analista` e `id_asignador` identifican al propio
   analista, con fecha de servidor. Después pulsa **Iniciar atención**.
2. El analista asignado revisa sus solicitudes con los servicios/endpoints
   existentes. EMITIR conserva su revisión favorable y deja **APROBADA**:
   no existe certificado todavía, ni descarga PDF. OBSERVAR y NO_EMITIR
   mantienen OBSERVADA y DENEGADA, con motivo obligatorio.
3. La aclaración la registra ahora **el analista responsable**: el scope se
   exige también en backend, no solo en Angular. Se conservan motivo original,
   recibo idempotente, observación anexada y control de versión de segunda revisión.
4. `director-demo` consulta las solicitudes APROBADA en su bandeja y confirma
   cada firma simulada. No puede registrar, asignar, iniciar atención, revisar,
   aclarar, descargar como analista ni cerrar casos. El analista no puede firmar.
5. Confirmar crea certificado + recibo técnico + transición APROBADA → EMITIDA
   **en una transacción**. No crea otra revisión administrativa ni otro caso.
   El analista recupera el PDF **v4 existente**, incluidos los datos del exdocente,
   y puede consultar quién confirmó/cuándo en su historial.
6. Cierre explícito por el analista, solo con solicitudes EMITIDA con certificado
   consistente, DENEGADA o CERRADA_SIN_EMISION. REGISTRADA, EN_REVISION,
   OBSERVADA y **APROBADA** impiden cerrar. Consultas y PDF sobreviven al cierre
   mientras viva la base H2.

No hay otro flujo de solicitudes o de PDF, ni una copia del formulario.
Los constructores anteriores conservan el comportamiento del sandbox técnico
heredado; el host **synthetic-pdf** ensambla las opciones nuevas en los mismos
servicios. El certificado interno agrupado no se modifica.

### Compatibilidad y simulación

APROBADA ya pertenece al catálogo V2 y a su CHECK sintético. La nota V2
«el analista resuelve sin segunda aprobación» y la regla anterior del proyecto
**no describen este nuevo recorrido H2**: se documenta la excepción solicitada
por el tutor, sin modificar DBML ni declarar aprobada una migración institucional.

La firma es **únicamente una confirmación técnica de demostración**. Se registra
el usuario real de la sesión ficticia `director-demo` (persona 7602), no se crea
un director firmante institucional ni una imagen/clave privada. No se firman
criptográficamente los bytes ni se agrega una rúbrica al PDF; el espacio de
firma de v4 permanece vacío y el documento conserva su aviso no oficial.

### Seguridad, idempotencia y concurrencia

- Capacidades nuevas `CONFIRM_EXTERNAL_SIGNATURE` y `VIEW_DIRECTOR_DASHBOARD`,
  concedidas solo a la combinación alias/persona/rol del director en el host H2.
  Registro/aclaración pasan a los dos analistas del catálogo cerrado.
  No se confía en roles/actores/fechas del cliente. La identidad y permisos se
  revalidan en cada petición; la confirmación bloquea y verifica el rol vigente.
- Sesión y CSRF existentes, denegación por defecto, endpoints sin caché.
  Los componentes cancelan respuestas y retiran datos al cambiar de sesión.
- La confirmación admite **solo `expectedReviewId` entero positivo**:
  última revisión favorable, caso EN_REVISION, solicitud APROBADA, sin certificado.
  Rechaza solicitudes internas, de otro caso, negativas y revisiones obsoletas.
- Bloqueo **caso → solicitud**, igual que revisión/aclaración/cierre.
  Dos firmas simultáneas recuperan un mismo recibo y certificado. El replay
  conserva identificador/usuario/fecha, incluso tras relogin y cierre del caso.
  Un replay de revisión favorable no agrega revisiones después de la firma.
- Falla de inserción de recibo o transición final revierte toda la emisión.
  Falla posterior de descarga PDF no modifica la emisión confirmada.
- Sin autoactivación de controllers/repositorios nuevos en `mock`/`wso2`
  habituales. No se habilitan en el host institucional.

## Persistencia adicional exclusivamente H2

`backend/src/test/resources/requests/director-demo-fixture.sql` se carga en
`TechnicalPdfConfiguration`, después del fixture agrupado aprobado y con motor
H2 ya verificado. No es una migración ni se ejecuta sobre Oracle.

| Tabla | Contenido |
|---|---|
| `DEMO_SIGNATURE_CONFIRMATION` | PK solicitud; FK revisión, actor y certificado; fecha técnica. UNIQUE revisión y certificado. Recibo inmutable, sin guardar el PDF. |
| `DEMO_PROJECT_DEPARTMENT` | PK/FK proyecto y departamento ficticio. Una adscripción por proyecto. |

Solo se añaden dos adscripciones: proyecto 8801 a **Departamento de Computación · Demo**
y 8802 a **Departamento de Ciencias · Demo**. No se añaden personas ni proyectos.
Las relaciones exactas revisión–solicitud y certificado–solicitud se comprueban
en el servicio/transacción antes de persistir el recibo.
No se modifican ni eliminan filas históricas del fixture.

La H2 sigue siendo efímera: reiniciar el backend restablece el laboratorio,
incluidos firmas, casos y certificados de la sesión anterior.

## Dashboard

- `/certificados/dashboard`, menú **Dirección → Resumen de investigación**.
- Total: COUNT de `PROYECTO_INVESTIGACION`, sin multiplicar por participaciones.
- Finalizados: únicamente **CERRADO o LIQUIDADO**.
- En ejecución: únicamente **EN_EJECUCION**.
- EN_CIERRE no se cuenta como finalizado. No se deducen estados por fechas.
- Gráfico horizontal por departamento, calculado por backend a partir de la
  adscripción H2 explícita. Un proyecto sin adscripción aparece como
  **Sin departamento**; no se infiere el departamento desde personas.
- Datos iniciales: **2 total, 1 finalizado, 1 en ejecución**; dos barras de 1.
- Barras CSS con texto accesible, colores del tema y controles PrimeNG:
  no se instala Chart.js ni otra dependencia.
- `/certificados/firmas`, menú **Dirección → Pendientes de firma**, paginación
  y conteo backend, orden por revisión/solicitud.

Contratos nuevos, únicamente en la composición H2:

```text
GET  /api/v1.0/private/director/dashboard
GET  /api/v1.0/private/director/pending-signatures?page=0&size=20
POST /api/v1.0/private/director/cases/{caseId}/requests/{requestId}/signature
     {"expectedReviewId":13000}
```

## Modales y UI

- Clase acotada `.certificate-dialog`: cabecera/pie separados, espaciado uniforme,
  campos y textos de ayuda, feedback accesible, contenido desplazable y botones
  adaptables; respeta tema y estilos PrimeNG.
- Registro: confirmación resumida antes del envío; acceso directo **Atender caso**.
- Revisión e historial: el editor existente pasa a diálogo; explica que EMITIR
  aún no emite el documento. Aclaración conserva su formulario en diálogo.
- Firma y cierre: confirmaciones específicas con resumen, avisos y reintentos.
- Modal interno de **detalle de participación** recibe el mismo estilo.
  **No se añade un paso/modal de confirmación a Generar certificado**: conserva
  la generación interna directa aprobada, sus límites y doble clic protegido.
- No se pueden cerrar operaciones en curso o respuestas inciertas que requieren
  reintento del mismo comando. Se bloquea reapertura durante la animación de
  cierre, hasta `onHide`; no se reconstruyen diálogos por cada cambio de detección.
- No se toca la corrección de transiciones/parpadeo de los filtros.
- Inspección focalizada de modales a **1365×1000** y **390×844**, con comprobación
  de límites de viewport y ausencia de desbordamiento horizontal del diálogo.

## Validación ejecutada

### Backend — 104/104, Gradle nativo 0

| Prueba focalizada | Casos |
|---|---:|
| DirectorDemoHttpTest | 11 |
| AdministrativeFollowupHttpTest | 7 |
| ExternalReviewHttpTest | 8 |
| ExternalReviewServiceTest (compatibilidad del constructor heredado) | 15 |
| GroupedCertificateHttpTest | 10 |
| GroupedCertificateRendererTest | 10 |
| Sigi4cDemoAdministrativePolicyTest | 13 |
| ReceptionProfileIsolationTest | 2 |
| CertificatePreviewAssetsTest | 20 |
| CertificatePdfGeneratorTest | 8 |

Incluyen registro/asociación y su rollback, espera de firma sin PDF/cierre,
aislamiento de segundo analista, director sin acciones de analista,
OBSERVAR/aclaración/segunda revisión, revocación, CSRF/cuerpo estricto,
replays, firma concurrente, carrera firma/cierre y rollback de recibo/transición.
Dashboard verifica 2/1/1 y cambios de estados/adscripción dentro de H2 de prueba.
Regresión interna agrupada y recursos v4 aprobados sin alterar plantillas.

Desde `backend/`, JDK 17:

```bash
bash ./gradlew --offline --no-daemon test \
  --tests '*DirectorDemoHttpTest' \
  --tests '*AdministrativeFollowupHttpTest' \
  --tests '*ExternalReviewHttpTest' \
  --tests '*ExternalReviewServiceTest' \
  --tests '*GroupedCertificateHttpTest' \
  --tests '*GroupedCertificateRendererTest' \
  --tests '*Sigi4cDemoAdministrativePolicyTest' \
  --tests '*ReceptionProfileIsolationTest' \
  --tests '*CertificatePreviewAssetsTest' \
  --tests '*CertificatePdfGeneratorTest'
```

### Angular — 110 casos con aserciones satisfactorias

Incluyen dashboard/bandeja/firma, servicio HTTP/CSRF, menú, recepción,
revisión/aclaración, cierre, entrada al módulo y regresión de selección/PDF
agrupado. Sin suites generales. Karma informó **TOTAL: 110 SUCCESS**, pero
no cerró por sí solo: el supervisor envió SIGTERM **solo a su grupo de procesos**
después de 100 s, salida supervisada `124` (proceso `-15`). No se presenta
como una salida nativa satisfactoria del runner.

Log: `/tmp/opencode/sigi-tutor2-karma-final.log`.

Desde `frontend/`, con Chromium en `CHROME_BIN`:

```bash
npm test -- --watch=false --browsers=ChromeHeadless --progress=false \
  --include='src/app/modules/certificados/pages/director-demo/*.spec.ts' \
  --include='src/app/modules/certificados/pages/reception/*.spec.ts' \
  --include='src/app/modules/certificados/pages/administrative-cases/*.spec.ts' \
  --include='src/app/modules/certificados/pages/portfolio-entry/*.spec.ts' \
  --include='src/app/modules/certificados/components/external-request-review/*.spec.ts' \
  --include='src/app/modules/certificados/components/external-clarification/*.spec.ts' \
  --include='src/app/modules/certificados/components/grouped-certificate/*.spec.ts' \
  --include='src/app/modules/certificados/pages/participation-portfolio/grouped-selection.component.spec.ts' \
  --include='src/app/modules/certificados/services/director-demo.service.spec.ts' \
  --include='src/app/modules/certificados/services/external-review.service.spec.ts' \
  --include='src/app/modules/certificados/services/clarification.service.spec.ts' \
  --include='src/app/layout/app.menu.component.spec.ts'
```

Compilación `npm run build -- --configuration=synthetic-pdf`: correcta.
Se conserva la advertencia CommonJS heredada de `fast-sha256`.
No se actualizaron dependencias. Node 24 disponible en este equipo no es una
línea soportada oficialmente por Angular 17; para reproducir, seguir la guía H2.

### Navegador real y PDF

Brave propio + Angular real + Spring Boot/H2 real en puertos efímeros.
Recorrido completo mediante controles de pantalla, sin usar servicios abiertos:

- Caso registrado por Analista Uno y asociado a sí mismo.
- Proyecto favorable APROBADA, libro observado/aclarado/aprobado en segunda
  revisión, publicación denegada; cierre deshabilitado.
- Director ve dashboard correcto y dos pendientes; doble clic en confirmación
  envía una única petición por firma.
- Analista vuelve, descarga los dos PDF y confirma cierre.
- Docente abre el detalle responsive y genera PDF agrupado mixto 8104+8105.
- Sin excepciones JavaScript ni peticiones HTTP externas.

Evidencia final: `/tmp/opencode/sigi-tutor2-browser-GeHXVb/`, con `result.json`,
capturas desktop/móvil y PDF. También hubo un primer intento del script fallido
por esperar el texto del historial antes de que apareciera el formulario de
segunda revisión; se corrigió **la espera de instrumentación**, no se oculta
ese intento (`sigi-tutor2-browser-2m9SQo`). Dos recorridos posteriores completos.

Smoke reproducible desde la raíz, con JDK 17, dependencias instaladas y Brave
(o `BROWSER_BIN`):

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 \
  node frontend/scripts/tutor-feedback-browser-check.mjs
```

El auxiliar `tutorFeedbackBrowserHost` usa **el mismo ensamblaje** H2 en puerto
0, no un flujo alternativo. El script crea proxy/Angular/navegador propios en
puertos temporales y cierra solo sus hijos. Los puertos manuales 18086/14206
estaban ocupados y no se reutilizaron ni reiniciaron.

## Guía breve para mostrar al tutor

Cuando el responsable decida cargar el código nuevo, arranca los mismos comandos
de la entrega 1; **no lanzar otra instancia encima de los puertos ocupados**.
La actualización backend requiere un reinicio voluntario y pierde la sesión H2
anterior. Esta entrega no reinició esos servicios.

```bash
# Terminal backend, JDK 17
cd /home/erick/Downloads/Proyectos/sigi-certificados/backend
bash ./gradlew --no-daemon syntheticPdfDemo
```

```bash
# Otra terminal, dependencias ya instaladas
cd /home/erick/Downloads/Proyectos/sigi-certificados/frontend
npm start -- --configuration=synthetic-pdf
```

Abre `http://127.0.0.1:14206/#/login`, sin contraseña:

1. **Analista Uno** → Registrar caso externo → consultar `SYNTHETIC-EXT-1`.
   Correo ficticio `.test`, fecha pasada, asunto/resumen, participaciones
   **8301, 8302, 8303** → Registrar caso → Confirmar registro → Listo → Atender caso.
2. Iniciar atención. Revisa **8301/EMITIR**, **8302/OBSERVAR** con motivo y
   **8303/NO_EMITIR** con motivo. 8301 queda APROBADA sin PDF; no se puede cerrar.
3. En 8302, Registrar aclaración → referencia y resumen → Confirmar aclaración.
   Consulta el historial y confirma EMITIR en la segunda revisión. Sigue sin PDF.
4. Sal → **Director administrativo** (`director-demo`) → Resumen de investigación
   (2/1/1 y dos departamentos) → Pendientes de firma.
   En cada una de las dos solicitudes: Confirmar firma → Confirmar firma simulada
   → Listo. No hay menú de registro/asignación.
5. Sal → **Analista Uno** → Mis casos asignados → Abrir → Actualizar.
   Descarga los dos PDF. En historial verifica usuario/fecha de firma simulada.
   Cerrar caso → Confirmar cierre. Historial y PDF siguen disponibles.
6. Como regresión, entra como **Docente Uno** → selecciona **8104 + 8105** →
   Generar certificado: un PDF de dos páginas, sin solicitud ni firma del director.

**8301–8303 son participaciones**: no introducirlas como IDs de solicitud.
Usar los IDs de caso/solicitud devueltos por la propia ejecución.
Pasos ampliados en [§D de la guía H2](../GUIA_DEMO_H2.md#d-flujo-externo-completo).

## Archivos de esta entrega

Nuevos backend:

```text
backend/src/main/java/ec/edu/espe/sigi/certificates/core/controller/administration/DirectorDemoController.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/dto/administration/DirectorDemoDTO.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/repository/administration/DirectorDemoRepository.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/repository/administration/JdbcDirectorDemoRepository.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/administration/DirectorDemoService.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/DirectorDemoHttpTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/TutorFeedbackBrowserHost.java
backend/src/test/resources/requests/director-demo-fixture.sql
```

Modificados backend (algunos ya eran cambios locales previos):

```text
backend/build.gradle
backend/src/main/java/ec/edu/espe/sigi/certificates/config/MockSecurityConfig.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/dto/administration/ExternalReviewDTO.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/repository/administration/ExternalReviewRepository.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/repository/administration/JdbcExternalReviewRepository.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/administration/ExternalReviewService.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/administration/AdministrativeFollowupService.java
backend/src/main/java/ec/edu/espe/sigi/certificates/core/service/reception/ReceptionService.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoHost.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoAdministrativePolicy.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoAdministrativePolicyTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/AdministrativeFollowupHttpTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/ExternalReviewHttpTest.java
```

Nuevos frontend:

```text
frontend/src/app/modules/certificados/interfaces/director-demo.interface.ts
frontend/src/app/modules/certificados/services/director-demo.service.ts
frontend/src/app/modules/certificados/services/director-demo.service.spec.ts
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.ts
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.html
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.scss
frontend/src/app/modules/certificados/pages/director-demo/director-demo.component.spec.ts
frontend/scripts/tutor-feedback-browser-check.mjs
```

Modificados frontend:

```text
frontend/src/app/core/auth/auth.types.ts
frontend/src/app/layout/app.menu.component.ts
frontend/src/app/layout/app.menu.component.spec.ts
frontend/src/app/modules/certificados/certificados.module.ts
frontend/src/app/modules/certificados/certificados-routing.module.ts
frontend/src/app/modules/certificados/interfaces/external-review.interface.ts
frontend/src/app/modules/certificados/pages/portfolio-entry/portfolio-entry.component.ts
frontend/src/app/modules/certificados/pages/reception/reception.component.ts
frontend/src/app/modules/certificados/pages/reception/reception.component.html
frontend/src/app/modules/certificados/pages/reception/reception.component.spec.ts
frontend/src/app/modules/certificados/pages/administrative-cases/administrative-cases.component.ts
frontend/src/app/modules/certificados/pages/administrative-cases/administrative-cases.component.html
frontend/src/app/modules/certificados/pages/administrative-cases/administrative-cases.component.spec.ts
frontend/src/app/modules/certificados/components/external-request-review/external-request-review.component.ts
frontend/src/app/modules/certificados/components/external-request-review/external-request-review.component.html
frontend/src/app/modules/certificados/components/external-request-review/external-request-review.component.spec.ts
frontend/src/app/modules/certificados/components/external-clarification/external-clarification.component.ts
frontend/src/app/modules/certificados/components/external-clarification/external-clarification.component.html
frontend/src/app/modules/certificados/components/external-clarification/external-clarification.component.spec.ts
frontend/src/app/modules/certificados/components/participation-detail/participation-detail.component.html
frontend/src/styles.scss
```

Documentación: este informe, `docs/GUIA_DEMO_H2.md` y `docs/tesis/estado_actual.md`.
El árbol ya tenía numerosos cambios y eliminaciones antes de esta entrega:
no se revierten, no se atribuyen a esta tarea y no se realizan commits.

## Límites y cierre

- Confirmación de firma, mapeo de departamentos y reglas del laboratorio
  **no equivalen a una implementación institucional**; faltan aprobación de
  proceso, firmante/imagen autorizados y fuente oficial de adscripción.
- No se modifican plantillas v4/v5, lógica agrupada aprobada, Oracle/DBML,
  scripts institucionales ni copia independiente `sigi-certificados-h2-demo`.
- Sin Docker, WSO2 o datos reales; sin suites generales, cambios de dependencias,
  commits, publicación GitHub ni reinicios de servicios del usuario.
- Se detiene la entrega 2 aquí. No se avanza a integraciones ni funcionalidades nuevas.

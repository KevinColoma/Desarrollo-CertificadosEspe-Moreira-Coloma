# Tutor — entrega 1/2, generación interna directa H2

Fecha: 2026-12-12. Alcance: **proyecto original `sigi-certificados`**.
Sin cambios en la copia GitHub, Oracle, sus migraciones ni servicios existentes.

## Implementación

- El docente selecciona filas del portafolio y pulsa **Generar certificado**.
  Un POST devuelve un solo PDF; no crea `SOLICITUD_CERTIFICADO`, caso ni revisión.
  La selección persiste entre filtros/páginas y se descarta al cambiar sesión.
- Se ocultan la bandeja y el paso «Solicitar certificado» únicamente en el
  recorrido `synthetic-pdf`. Las rutas/consultas históricas siguen disponibles
  para sus consumidores anteriores.
- Ruta nueva: `POST /api/v1.0/private/me/grouped-certificates/generate`,
  cuerpo `{"participationIds":[8104,8105]}`. Solo IDs enteros distintos,
  positivos, entre 1 y 50; el backend obtiene identidad y detalles, revalida
  titularidad de **todos** los elementos y permiso de consulta, y exige sesión,
  CSRF y `GENERATE_OWN_GROUPED_CERTIFICATE`.
- Servicio/controlador sin autoactivación. La composición y concesión del
  permiso existen únicamente en `Sigi4cDemoHost`, modo `--synthetic-pdf`,
  con H2 y loopback. No se habilita en el host normal, WSO2 u Oracle.
- `research-demo-v5` reutiliza renderizador, motor PDF y los tres recursos
  autorizados de v4. Un elemento empieza en página nueva; el texto extenso
  puede continuar en otras páginas del **mismo documento**. Pie en el margen
  paginado con identificador, página y aviso visible, sin firma oficial.
  La ruta antigua conserva su límite de una página/1 MiB; la nueva admite
  hasta 100 páginas/5 MiB, en memoria y sin red.
- Estado de proyecto tomado del DTO/modelo, con etiqueta legible y código
  almacenado: por ejemplo `En ejecución (EN_EJECUCION)`. Se muestran todos los
  proyectos vinculados de una actividad, o «Sin proyectos vinculados».
  No se infieren estados ni liquidaciones desde fechas.

## Persistencia exclusivamente H2

Nuevo fixture opt-in `grouped-certificate-fixture.sql`, cargado únicamente al
componer el repositorio agrupado y después de verificar que el motor sea H2:

- `DEMO_GROUPED_CERTIFICATE`: titular, selección canónica, identificador,
  fecha, versión de plantilla y snapshot HTML generado/escapado en servidor.
- `DEMO_GROUPED_CERTIFICATE_ITEM`: certificado, participación, titular y orden.
  PK/UNIQUE evitan elementos/posiciones repetidos; FK compuestas garantizan que
  cabecera y participaciones pertenecen al mismo titular.
- `UNIQUE(owner_id, selection_key)` usa los IDs ordenados; no un hash sujeto
  a colisiones. Un bloqueo transaccional de la persona serializa las emisiones
  concurrentes del mismo titular. Cabecera, snapshot y elementos confirman o
  revierten juntos.
- Misma persona + mismo conjunto (independientemente del orden) recupera el
  mismo certificado, también tras recargar o volver a iniciar sesión. Otra
  combinación produce un documento distinto; se permite reutilizar una
  participación en combinaciones diferentes.
- Se conserva el snapshot para que un reintento no cambie nombre, estado,
  fecha o contenido ya emitidos. Se revalida acceso antes de regenerarlo.
  Los bytes PDF **no se almacenan**: una descarga fallida puede repetirse sin
  nueva emisión. La identidad del certificado/contenido es estable, no se
  promete identidad binaria del PDF generado.
- Datos mínimos nuevos: proyecto **8802/CERRADO**, participación **8111** del
  docente 7101 y función Coordinador; segundo vínculo de publicación 8902 con
  8802. No se modifica ni borra ninguna fila histórica del fixture anterior.

Esto es un agregado sintético separado: **no inserta varios elementos dentro
de la FK de V2** y no modifica `CERTIFICADO` ni `SOLICITUD_CERTIFICADO`.
La regla anterior «una participación → un certificado» queda sustituida solo
para este recorrido interno H2; el flujo externo mantiene sus solicitudes
individuales.

### Adaptación institucional pendiente

V2 no representa certificados agrupados/directos. Requerirá diseñar y aprobar
un agregado documento–elementos (1:N), el vínculo con las solicitudes
individuales cuando existan, titularidad, unicidad/reemisión, versión de
plantilla/snapshot y referencia histórica al firmante autorizado. Deben
migrarse contratos y datos preservando certificados existentes. No se propone
ejecutar DDL aquí ni reutilizar una FK singular para varios IDs. Elegibilidad,
firma, vigencia y texto institucional siguen pendientes de aprobación.

## Validación focalizada

- **60 casos backend aprobados**, sin errores ni omisiones: 10 HTTP nuevos
  agrupados, 10 renderer v5, 7 seguimiento externo, 5 demo interna heredada,
  20 recursos v4 y 8 generador antiguo.
- Cobertura: proyecto, varios proyectos, varias actividades, mezcla, estados
  reales incluidos cambios de fuente, actividad con cero/dos proyectos,
  escape de contenido, texto largo/multipágina, un documento con todos los
  elementos, rechazo de selección vacía/duplicada/ajena, roles/CSRF/sesión,
  revocación en vivo, doble envío concurrente, replay invertido/relogin,
  rollback e interrupción de la generación PDF.
- **34 casos Angular con aserciones satisfactorias**: generación/Blob/CSRF,
  selección y componentes externos. Karma no terminó por sí solo tras
  `TOTAL: 34 SUCCESS`; el supervisor cerró su propio grupo tras 90 s
  (`124`), no se presenta como salida nativa 0.
- Compilación Java 17 y Angular `synthetic-pdf` correctas. Node disponible:
  24.14.1; queda la advertencia de compatibilidad de Angular 17, CommonJS
  heredado y CSS autoprefixer. No se actualizaron dependencias.
- Navegador propio Brave/Angular/H2: tres variantes reales y repetición,
  cuatro respuestas 200, una descarga por doble clic y mismo ID en reintento.
  PDF A4 de 1/3/2 páginas, inspección raster de v5 y pie visible. v4 no se
  modificó. Evidencia final en `/tmp/opencode/sigi-grouped-browser-zXbJ6A/`
  (`result.json`, captura y PDF).
- Los procesos de prueba propios se cerraron; no se reutilizaron ni reiniciaron
  servicios del usuario. No hubo conexiones Oracle/WSO2/Docker ni suites generales.

Comando backend (desde `backend/`, con JDK 17):

```bash
bash ./gradlew --offline --no-daemon test \
  --tests '*GroupedCertificateHttpTest' \
  --tests '*GroupedCertificateRendererTest' \
  --tests '*AdministrativeFollowupHttpTest' \
  --tests '*CertificatePreviewAssetsTest' \
  --tests '*CertificatePdfGeneratorTest' \
  --tests '*Sigi4cFullSyntheticDemoHttpTest'
```

Comando Angular focalizado (requiere un Chromium configurado en `CHROME_BIN`):

```bash
npm test -- --watch=false --browsers=ChromeHeadless --progress=false \
  --include='src/app/modules/certificados/components/grouped-certificate/*.spec.ts' \
  --include='src/app/modules/certificados/pages/participation-portfolio/grouped-selection.component.spec.ts' \
  --include='src/app/modules/certificados/components/external-request-review/*.spec.ts' \
  --include='src/app/modules/certificados/components/external-clarification/*.spec.ts'
```

Smoke de navegador opcional desde la raíz: con `JAVA_HOME` apuntando a JDK 17,
`node frontend/scripts/grouped-certificate-browser-check.mjs`. Requiere puertos
18086/14206 libres, Brave disponible (o `BROWSER_BIN`) y dependencias instaladas;
rechaza puertos ocupados y cierra solo sus hijos. No usarlo para sustituir o
cerrar una sesión manual.

## Archivos de esta entrega

Backend, bajo `backend/src/main/java/ec/edu/espe/sigi/certificates/`:

```text
config/MockSecurityConfig.java
core/controller/certificates/GroupedCertificateController.java
core/dto/certificates/GroupedCertificateRequestDTO.java
core/model/certificates/GroupedCertificateDocument.java
core/model/identity/IdentityPermission.java
core/repository/certificates/GroupedCertificateRepository.java
core/service/certificates/GroupedCertificateService.java
core/service/certificates/CertificatePreviewRenderer.java
core/service/certificates/CertificatePdfGenerator.java
```

Backend, recursos/pruebas:

```text
backend/src/main/resources/certificates/preview/research-demo-v5.html
backend/src/test/resources/requests/grouped-certificate-fixture.sql
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoHost.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoAdministrativePolicy.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cGroupedCertificateRepository.java
backend/src/test/java/ec/edu/espe/sigi/certificates/config/sigi4c/GroupedCertificateHttpTest.java
backend/src/test/java/ec/edu/espe/sigi/certificates/core/service/certificates/GroupedCertificateRendererTest.java
```

Frontend, bajo `frontend/src/app/`:

```text
core/auth/auth.types.ts
modules/certificados/certificados.module.ts
modules/certificados/services/grouped-certificate.service.ts
modules/certificados/components/grouped-certificate/grouped-certificate.component.ts
modules/certificados/components/grouped-certificate/grouped-certificate.component.spec.ts
modules/certificados/components/participation-detail/participation-detail.component.ts
modules/certificados/components/participation-detail/participation-detail.component.html
modules/certificados/pages/portfolio-entry/portfolio-entry.component.ts
modules/certificados/pages/participation-portfolio/participation-portfolio.component.ts
modules/certificados/pages/participation-portfolio/participation-portfolio.component.html
modules/certificados/pages/participation-portfolio/grouped-selection.component.spec.ts
```

Además: `frontend/scripts/grouped-certificate-browser-check.mjs`,
`docs/GUIA_DEMO_H2.md`, `docs/tesis/estado_actual.md` y este informe.
El árbol tenía cambios previos sin commit: no se atribuyen a esta entrega.

## Prueba manual

Pasos y las tres selecciones exactas en
[§C de la guía H2](../GUIA_DEMO_H2.md#c-flujo-interno-directo--entrega-del-tutor-12).
Se detiene esta entrega aquí: no cambia el flujo externo, dashboard ni modales
generales previstos para la entrega 2.

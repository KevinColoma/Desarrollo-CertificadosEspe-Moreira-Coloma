# Campana de notificaciones — laboratorio H2

## Alcance

Exclusivo del proyecto original, backend `syntheticPdfDemo` y frontend
`--configuration=synthetic-pdf`. No cambia permisos, estados, revisión,
firma, PDF, Oracle, DBML ni la copia compartida. No envía correos.

El módulo exporta `NotificationBellModule` al host: el componente no depende
del layout. La topbar lo coloca junto a los controles de tema de escritorio
y móvil, compartiendo una única instancia del servicio de consulta.
Sin librerías nuevas, WebSockets, colas ni eventos adicionales.

## Origen real y lectura

- **Director:** reutiliza `DirectorDemoService.pending()`, con exactamente los
  mismos filtros y autorización de la bandeja. Una solicitud APROBADA tras
  EMITIR produce un aviso; confirmar la firma la retira del siguiente sondeo.
  Abrir o cerrar el menú no descarta el aviso. El destino es `/certificados/firmas`.
- **Analista:** consulta recibos existentes de `DEMO_SIGNATURE_CONFIRMATION`
  vinculados con solicitud EMITIDA, certificado y caso a su cargo. No hay
  aviso antes de confirmar realmente la firma. Cada solicitud tiene un solo
  recibo, incluso al reintentar la firma. El destino es su caso.
- **Lectura:** acción explícita «Marcar como leído», independiente de abrir
  el caso o descargar el PDF. Solo persiste la pareja `(actor_id,id_solicitud)`
  en `DEMO_NOTIFICATION_READ`, con PK y FK. `MERGE` es idempotente incluso
  con clics concurrentes; no actualiza recibos, firmas ni certificados.
- Las consultas filtran el responsable actual del caso. Las marcas de un
  usuario no afectan a otro, tampoco ante reasignación. Un caso cerrado
  conserva sus avisos firmados sin leer; cerrar no equivale a leer.

## API y seguridad

| Método | Ruta relativa a `/api/v1.0/private` | Control existente |
|---|---|---|
| GET | `/certificate-notifications` | CONFIRM_EXTERNAL_SIGNATURE o VIEW_ASSIGNED_EXTERNAL_CASES |
| POST | `/certificate-notifications/{requestId}/read` | VIEW_ASSIGNED_EXTERNAL_CASES y caso propio firmado |

El backend toma identidad y permisos de la sesión, revalida el rol vigente
y no acepta un usuario destino del cliente. La escritura requiere CSRF.
Aviso ajeno/inexistente: 404. Sin sesión: 401; rol no autorizado: 403.
Respuestas de datos con `Cache-Control: no-store`.

Ensamblaje explícito solo en el host H2 opt-in, con comprobación JDBC del motor.
La configuración habitual/Oracle no crea el servicio ni habilita las rutas.
No se añaden autoridades al catálogo ni se amplían permisos de los roles.

## Consulta Angular y presentación

Consulta inmediata al activar una sesión autorizada y cada **15 segundos**.
Abrir la campana también actualiza. `exhaustMap` evita peticiones GET
solapadas. No se crean dos temporizadores por las variantes responsive.

Al cerrar/cambiar sesión se cancelan las consultas y escrituras en curso,
se vacía el contador y se retiran los avisos anteriores. Una respuesta GET
antigua no restaura un aviso cuya lectura ya confirmó el backend.
Los errores transitorios conservan los últimos avisos y reintentan; 401/403/404
detienen la consulta. No se guardan notificaciones ni roles en localStorage.

OverlayPanel de PrimeNG con controles accesibles, cierre y foco; el panel usa
los tokens de la hoja de tema cargada y no interpola colores. Navegar usa el
router normal y respeta las guardas de formularios/operaciones existentes.
La lectura solo reduce el contador después de una respuesta satisfactoria.

## Demostración

1. En el laboratorio actualizado, abrir **dos perfiles de navegador separados**
   o una ventana normal y otra privada: las pestañas normales comparten sesión.
2. Ingresar como `analista-uno` y como `director-demo`.
3. El analista registra un caso para el exdocente sintético, selecciona una
   participación libre, inicia atención y confirma **EMITIR** en la revisión.
   Queda APROBADA y pendiente de firma, todavía sin PDF.
4. En hasta aproximadamente 15 segundos de navegador activo, el director ve
   el contador. Campana → **Ir a firmas pendientes** → **Confirmar firma** →
   **Confirmar firma simulada** → **Listo**.
5. El aviso del director desaparece con la siguiente consulta. El analista,
   sin recargar, recibe «El certificado del caso … ya fue firmado…».
6. Campana del analista → **Abrir caso** → **Descargar PDF**.
7. Campana → **Marcar como leído**: desaparece del contador y no reaparece
   al volver a iniciar sesión mientras esa H2 siga activa.

## Límites deliberados

- H2 es en memoria: sus lecturas y los registros creados duran hasta detener
  el laboratorio. No se hace migración ni actualización en caliente.
- No se han reiniciado servicios del usuario. Para activar el ensamblaje nuevo,
  el usuario iniciará de nuevo su laboratorio cuando corresponda.
- El sondeo no es instantáneo; un navegador inactivo puede retrasar temporizadores.
- El menú del director muestra hasta 100 pendientes, con contador total real
  y enlace a la bandeja existente. No es un buzón histórico general.

## Pruebas focalizadas

Backend, con Java 17, desde `backend/`:

```bash
bash ./gradlew --offline --no-daemon test \
  --tests '*CertificateNotificationHttpTest' \
  --tests '*DirectorDashboardFixtureTest'
```

Seis casos nuevos HTTP/H2: flujo con PDF real/lectura/reingreso, aislamiento y
lectura por usuario, dos solicitudes por caso sin duplicados, sesión/CSRF/rol
vigente, lectura concurrente y ausencia de ensamblaje en el host H2 normal.
Tres regresiones del fixture comprueban el dashboard 8/4/4 y los datos previos.
Resultado: **9 pruebas backend aprobadas**, `BUILD SUCCESSFUL` con Java 17.

Angular: solo `certificate-notification.service.spec.ts`,
`notification-bell.component.spec.ts` y `app.topbar.component.spec.ts`.
Incluyen intervalos, suscriptores compartidos, sesión, cancelación, errores,
lectura confirmada, respuesta GET antigua, WSO2/build normal, guardas y UI.
Resultado: **21 pruebas satisfactorias**, `TOTAL: 21 SUCCESS`.
Karma requirió cierre asistido de su grupo propio después del total
(salida supervisada 124, proceso -15; no salida nativa 0).
Log: `/tmp/opencode/sigi-notifications-karma.log`.

Build `npm run build -- --configuration=synthetic-pdf` correcto.
Permanecen advertencias heredadas de `fast-sha256` (CommonJS) y
`justify-content: start` en estilos de la plantilla (Autoprefixer).

Recorrido real de dos sesiones, desde la raíz:

```bash
JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 node frontend/scripts/notification-browser-check.mjs
```

Inicia H2, Angular y Brave propios en puertos efímeros, sin tocar servicios
manuales. Espera los dos avisos automáticos sin recargas, navega desde ambos,
descarga el PDF real y marca lectura. Comprueba panel abierto en claro/oscuro
y escritorio/móvil con CSS retrasado 150 ms.

Resultado final: **recorrido completo satisfactorio**, con dos contextos
independientes y sin recarga manual del analista. Aviso del director en unos
14 s; confirmación del analista en unos 12 s. Enlace a firmas, firma real del
laboratorio, retirada del pendiente, enlace al caso, descarga PDF y lectura
con contador cero comprobados.
**Ocho comprobaciones visuales** (dos roles × escritorio/móvil × claro/oscuro):
panel y contenido sin recortes, nodos conservados, colores finales sin
interpolación y campana estable. Se conserva la animación de apertura; el
ajuste global de estilos afecta solo a la sombra del botón de cierre de este
panel PrimeNG. Capturas revisadas.
Evidencias: `/tmp/opencode/sigi-notification-browser-XqLGOY/`.

Los intentos previos identificaron esperas del script antes de completar la
carga del formulario y el cierre del overlay al cambiar de viewport; se
corrigieron las esperas, no el flujo de revisión/firma. La prueba de tema
también detectó la transición de sombra del cierre, corregida de forma acotada.

## Archivos

Rutas Java relativas a `backend/src/main/java/ec/edu/espe/sigi/certificates/`:

```text
config/MockSecurityConfig.java
core/controller/administration/CertificateNotificationController.java
core/dto/administration/CertificateNotificationDTO.java
core/repository/administration/CertificateNotificationRepository.java
core/repository/administration/JdbcCertificateNotificationRepository.java
core/service/administration/CertificateNotificationService.java
```

Rutas de pruebas relativas a `backend/src/test/`:

```text
java/ec/edu/espe/sigi/certificates/config/sigi4c/Sigi4cDemoHost.java
java/ec/edu/espe/sigi/certificates/config/sigi4c/CertificateNotificationHttpTest.java
resources/requests/notifications-demo-fixture.sql
```

Rutas relativas a `frontend/`:

```text
src/app/layout/app.layout.module.ts
src/app/layout/app.topbar.component.html
src/app/layout/app.topbar.component.scss
src/app/layout/app.topbar.component.spec.ts
src/styles.scss
src/app/modules/certificados/interfaces/certificate-notification.interface.ts
src/app/modules/certificados/services/certificate-notification.service.ts
src/app/modules/certificados/services/certificate-notification.service.spec.ts
src/app/modules/certificados/components/notification-bell/notification-bell.module.ts
src/app/modules/certificados/components/notification-bell/notification-bell.component.ts
src/app/modules/certificados/components/notification-bell/notification-bell.component.html
src/app/modules/certificados/components/notification-bell/notification-bell.component.scss
src/app/modules/certificados/components/notification-bell/notification-bell.component.spec.ts
scripts/notification-browser-check.mjs
README.md
```

Documentación: este informe, `docs/tesis/estado_actual.md` y `docs/GUIA_DEMO_H2.md`.

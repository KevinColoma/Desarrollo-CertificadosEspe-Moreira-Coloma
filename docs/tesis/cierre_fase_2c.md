# Cierre técnico — Fase 2C: sesión simulada en Angular

**Estado: Fase 2C validada.** El equipo confirmó una prueba manual en navegador con Angular, Spring Boot y Oracle XE 21c. Esta validación se suma a las compilaciones `local` y `wso2`, a las 19 pruebas de frontend y al recorrido previo con API simulada.

## 1. Implementación

El login conserva el diseño SIGI y ESPE: tarjeta PrimeNG, logotipo, colores del tema y ancho adaptable. El selector comienza vacío y ofrece exclusivamente estas identidades ficticias:

| Alias | Etiqueta |
|---|---|
| `docente-carlos` | Carlos Andrade Demo |
| `docente-lucia` | Lucía Méndez Demo |
| `analista-paula` | Paula Analista Demo |
| `analista-marco` | Marco Analista Demo |
| `director-fernando` | Fernando Director Demo |

El selector es parte del host local. El backend conserva la lista autorizada y resuelve la persona y sus roles. Angular no envía `ID_PERSONA`, roles ni permisos. `/certificados` sigue siendo un módulo de carga diferida, con una bienvenida provisional que no consulta el CRUD antiguo. El perfil y la barra superior muestran la identidad y los roles devueltos por el servidor.

## 2. Archivos creados y modificados

Las rutas de código de la tabla son relativas a `frontend/src/app/`.

| Estado | Archivos |
|---|---|
| Modificados — configuración y documentación | `frontend/angular.json`, `frontend/proxy.conf.json`, `frontend/README.md`, `docs/tesis/estado_actual.md` |
| Modificados — autenticación y acceso | `core/auth/auth.types.ts`, `core/auth/login/login.component.{ts,html,scss}`, `core/service/auth.service.ts`, `core/guards/auth.guard.ts`, `core/interceptor/api-interceptor.service.ts` |
| Modificados — host y módulo | `layout/app.topbar.component.{ts,html}`, `layout/not-found/not-found.component.spec.ts`, `modules/certificados/certificados-routing.module.ts`, `modules/certificados/certificados.module.ts` |
| Nuevos — autenticación y bienvenida | `core/auth/mock-identities.ts`, `core/auth/mock-session.client.ts`, `modules/certificados/pages/certificates-welcome/certificates-welcome.component.ts` |
| Nuevos — pruebas | `core/auth/login/login.component.spec.ts`, `core/guards/auth.guard.spec.ts`, `core/service/auth.service.spec.ts`, `layout/app.topbar.component.spec.ts`, `modules/certificados/pages/certificates-welcome/certificates-welcome.component.spec.ts` |
| Nuevo — documentación | `docs/tesis/cierre_fase_2c.md` |

## 3. Flujo del login y la sesión

1. **Entrada o recarga.** `AuthGuard` espera `GET /api/v1.0/private/me` antes de abrir una ruta protegida. Si no hay sesión, redirige a `/login`. Al visitar el login directamente también se consulta el contexto; solo una sesión ya confirmada permite ir a `/certificados` sin volver a seleccionar un alias.
2. **Inicio o cambio de identidad.** Tras la selección explícita, Angular solicita `GET /api/v1.0/dev/mock/csrf`. Usa la cabecera y el token devueltos en JSON y envía `POST /api/v1.0/dev/mock/session` con `{ alias }`. Después del `204` solicita otro token CSRF porque el backend rotó la sesión, y confirma nombre y roles con `/private/me` antes de mostrar el perfil.
3. **Identidad visible.** La cookie `SIGI_MOCK_SESSION` la gestiona el navegador; Angular no lee su valor. Los tokens CSRF se usan en memoria y los roles solo se muestran. Los permisos devueltos por el servidor no se guardan ni se usan para autorizar. Se elimina la antigua entrada mock de `localStorage` sin leerla, y ya no se agregan `X-Mock-User` ni `X-Mock-Role`.
4. **Cierre.** Angular obtiene un token nuevo y envía `DELETE /api/v1.0/dev/mock/session`. Con `204`, o si la API indica que ya no existe sesión, vacía el estado del frontend y redirige a `/login`. Si el cierre falla, muestra que no fue confirmado y permite reintentar sin afirmar que la cookie fue invalidada.
5. **Errores.** Se distingue el `401` de alias rechazado del `401` tras perder una sesión conocida. Se muestra un mensaje específico para `403` de validación, `503` de Oracle y fallos de conexión al backend.

WSO2 conserva el flujo institucional de inicio, Bearer y cierre de sesión, separado del cliente mock. Se comprobó su compilación, sin iniciar sesión ni contactar al proveedor.

## 4. Proxy Angular

`frontend/angular.json` fija la escucha del servidor de desarrollo en `127.0.0.1`. `frontend/proxy.conf.json` dirige `/api/v1.0` a `http://127.0.0.1:8080`. `changeOrigin: false` conserva el `Host` del navegador, coherente con el origen local que recibe Spring. Desde el navegador las llamadas siguen siendo relativas al mismo origen, por lo que la cookie y los tokens CSRF se usan sin exponer ninguno de los dos servicios fuera de loopback.

## 5. Compilación y pruebas

| Verificación | Resultado |
|---|---|
| Angular CLI, `build --configuration local` | Correcta con Node.js 20. |
| Angular CLI, `build --configuration wso2` | Correcta con Node.js 20. No activa WSO2. |
| `ng test --watch=false --browsers=ChromeHeadless` | **19 de 19 aprobadas** con Karma/Jasmine y Brave en modo headless. |
| Navegador y proxy de desarrollo con API simulada | Correcto con Brave y un servidor de prueba temporal, ambos en loopback. Se verificaron las cinco opciones, la redirección anónima, la cookie y CSRF tras iniciar sesión, los roles en el layout, la recarga y el cierre. El servidor de prueba comprobó que el proxy conservó `Host`, que el cliente solo envió el alias y que no recibió llamadas al CRUD ni cabeceras antiguas. |

Las pruebas cubren el catálogo y la selección explícita, el uso y la renovación de CSRF, el envío de credenciales de sesión y la ausencia de cabeceras antiguas, la restauración vía servidor, el guard durante una comprobación pendiente, el cierre y la revalidación tardía, los errores `401`, `403`, `503` y de conexión, los roles del layout y la ruta de bienvenida sin llamadas al CRUD.

### Validación manual con la integración real

El equipo ejecutó el frontend Angular en el navegador con Spring Boot en modo mock y Oracle XE 21c. Confirmó que el login ESPE se visualiza correctamente, conserva el diseño de SIGI y que la integración del inicio de sesión fue satisfactoria. Esta comprobación usó el backend real; el recorrido automatizado descrito arriba usó una API simulada. No se documentan valores de cookies, tokens ni credenciales.

## 6. Ejecución manual en entorno local

1. Arrancar el backend de 2B con el catálogo aprobado ya configurado y el perfil mock. Suministrar la configuración Oracle autorizada para `TESIS_APP_RO` por el mecanismo externo acordado. Desde `backend/`:

   ```bash
   APP_ENV=local SPRING_PROFILES_ACTIVE=mock bash ./gradlew bootRun
   ```

   Si el catálogo se carga desde un archivo externo, usar el `SPRING_CONFIG_ADDITIONAL_LOCATION` del entorno local. El backend debe quedar en loopback, puerto `8080`.

2. Desde `frontend/`, con Node.js 20:

   ```bash
   npm ci
   npm start
   ```

3. Abrir `http://127.0.0.1:4200/#/login`, seleccionar una identidad ficticia e ingresar. Verificar el nombre y los roles del perfil, recargar `/certificados` y cerrar la sesión. La navegación privada tras el cierre debe volver a `/login`.
4. Para las pruebas locales sin Oracle: `npm test -- --watch=false --browsers=ChromeHeadless`. Si Karma no localiza el navegador compatible con Chromium, exportar `CHROME_BIN` apuntando al ejecutable local.

## 7. Problemas encontrados

- El target de pruebas referenciaba `karma.conf.js`, ausente en el repositorio. El primer intento no llegó a ejecutar pruebas. Se eliminó esa referencia para usar la configuración integrada de Angular CLI.
- La prueba previa de `NotFoundComponent` intentaba importar como standalone un componente declarado en un NgModule. Se corrigieron la declaración de pruebas y sus dependencias de routing y botones.
- Una prueba del envío del login detectó un envío HTML que recargaba la página. Se enlazó el formulario reactivo con `formGroup` y el escenario pasó al repetir la suite.
- Se observaron advertencias de compilación heredadas: `fast-sha256` de `angular-oauth2-oidc` es CommonJS y el SCSS global contiene `justify-content: start`, sobre el que advierte Autoprefixer. No impiden el build.
- `plan_fase_2b.md` no estaba en el árbol de trabajo. Se contrastaron el cierre de 2B, el diseño anterior y las implementaciones de `MockSessionController` y `MeController`.

## 8. Riesgos y limitaciones

- El flujo mock solo es para una estación local y depende de que los cinco alias estén autorizados en su backend. No debe publicarse mediante un proxy compartido o túnel.
- La caducidad se detecta al comprobar la sesión o al recibir el siguiente error HTTP. No se agregó sondeo periódico.
- Las pruebas ordinarias del frontend usan respuestas HTTP simuladas. La validación manual cubrió la integración real del login mock en el entorno local. WSO2 se compiló, pero no se ejecutó una autenticación institucional.
- La bienvenida es provisional: no habilita consultas de investigación, solicitudes ni emisiones. Las decisiones de acceso permanecen en el backend.

## 9. Resumen de Git

- **Fase 2C:** `git diff --shortstat -- frontend` muestra 15 archivos rastreados modificados, 230 inserciones y 149 eliminaciones. Quedan también 8 archivos nuevos de frontend, este informe y la actualización de `estado_actual.md`, que contiene avances de 2B y 2C.
- **Fase 1:** [`cierre_fase_1.md`](../../cierre_fase_1.md) está presente y rastreado. Su contenido coincide byte a byte con el del commit `c192e29`; no hay una eliminación pendiente.
- **Fase 2B:** la implementación del backend está registrada en `cac6461`, incluido en la rama actual. El informe de 2B y `plan_fase_2b.md` siguen sin rastrear; el ADR-001 y el estado de la tesis conservan cambios documentales sin registrar. También permanece sin rastrear el informe de 2A en la raíz.
- **Revisión de secretos:** la inspección estática de los archivos de texto rastreados y nuevos no detectó credenciales reales. Solo se encontraron valores de ejemplo heredados, incluidos los del Compose de demostración. No hay archivos `.env` reales rastreados; `backend/.env` está ignorado y no se leyó su contenido.

No hay cambios de backend, Oracle, DBML ni scripts SQL atribuibles a este cierre. No se prepararon cambios en el índice ni se hicieron commits.

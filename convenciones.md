# Convenciones de Desarrollo — Módulo Certificados (SIGI)

Versión 2.1

## 1. Alcance

El módulo **certificados** es parte de SIGI y es responsable de su frontend, backend, API y esquema de base de datos.

- No accede directamente a tablas de otros módulos.
- Se integra con otros módulos por API, contrato o vista de solo lectura aprobada.
- Reutiliza autenticación, SSO, roles, layout y servicios transversales de SIGI.
- El esquema `CERTIFICADOS` es propiedad del módulo.
- Todo cambio de contrato con otros módulos se documenta y versiona.

### 1.1 Principios de diseño y seguridad

- Clean Code: nombres descriptivos, funciones y clases pequeñas, una sola responsabilidad, sin duplicación, sin código muerto y sin comentarios que expliquen código confuso.
- Modularidad: cada clase, componente y módulo tiene una responsabilidad clara; bajo acoplamiento y alta cohesión; toda funcionalidad nueva vive en `src/app/modules/<nombre-modulo>/`.
- Parametrización: no hardcodear URLs, credenciales, puertos, rutas, límites, roles, timeouts ni mensajes; usar configuración, propiedades o variables de entorno.
- Mantenibilidad: cambios pequeños, pruebas, documentación y convenciones consistentes; evitar dependencias innecesarias y soluciones específicas difíciles de reemplazar.
- Seguridad por defecto: validar entradas, aplicar mínimo privilegio, no registrar datos sensibles y proteger todo endpoint salvo excepción explícita.
- Secretos: nunca en el código, repositorio, logs, capturas ni documentación. Van en `.env` o en el gestor de secretos del entorno.
- `.env` no se versiona; se versiona `.env.example` con las variables y valores de ejemplo, sin credenciales reales.
- La configuración del frontend va en los archivos `environment.*.ts` y nunca contiene secretos; los secretos quedan en el backend.
- Toda configuración debe poder cambiarse sin recompilar cuando sea posible.

---

## 2. Stack

| Capa | Tecnología |
|---|---|
| Frontend | Angular 17+ |
| UI | PrimeNG, PrimeFlex, PrimeIcons |
| Gráficos y calendario | Chart.js, FullCalendar |
| Backend | Java 17+, Spring Boot 3+ |
| Persistencia | Oracle 19c+ |
| ORM | JPA / Hibernate |
| Mapeo | MapStruct |
| Boilerplate | Lombok con Getter, Setter y RequiredArgsConstructor |
| Seguridad | OAuth2 / OIDC con WSO2 y JWT |
| Build | Gradle o Maven |
| Pruebas | JUnit 5, Mockito, Jasmine/Karma, Playwright o Cypress |

---

## 3. Idioma

Todo el código, identificadores, base de datos, API, JSON, logs, commits, ramas y documentación técnica van en **inglés**. Solo los **comentarios** y el **texto visible para el usuario** van en **español**.

| Elemento | Idioma | Ejemplo |
|---|---|---|
| Paquetes, clases y métodos | Inglés | CertificateService, findByStatus() |
| Variables y constantes | Inglés | certificateId, MAX_FILE_SIZE |
| Tablas y columnas | Inglés, MAYÚSCULAS | CERTIFICATE, ISSUE_DATE |
| Esquema | Fijo institucional | CERTIFICADOS |
| Endpoints y JSON | Inglés | /certificates, issueDate |
| Comentarios | Español | // Valida que el certificado esté vigente |
| UI y mensajes al usuario | Español | "Certificado emitido correctamente" |
| Logs técnicos | Inglés | Certificate created successfully |
| Commits y ramas | Inglés | feat(certificates): add bulk upload |
| Documentación técnica | Inglés | README, ADR, OpenAPI |
| Carpeta del módulo | Fijo institucional | modules/certificados |
| Ruta visible del frontend | Español | /certificados |

Reglas:

- Sin tildes, ñ ni caracteres especiales en identificadores, tablas, columnas, rutas de API, ramas o commits.
- Sí se permiten tildes en comentarios, UI y mensajes al usuario.
- No mezclar idiomas dentro de un mismo identificador.
- Esta guía interna se mantiene en español; el código y la documentación técnica del proyecto van en inglés.

---

## 4. Arquitectura backend

Flujo obligatorio:

Solicitud HTTP → Controller → Service → Repository → Entity → Base de datos.

Un Controller no llama directamente a un Repository. Un Repository no contiene reglas de negocio.

Estructura de paquetes:

- config
- security
- core
  - controller/certificates
  - dto/certificates
  - mapper/certificates
  - service/certificates
  - repository/certificates
  - model/certificates
  - exception
  - validation
- utils

Paquete raíz sugerido: `ec.edu.espe.sigi.certificates`. Si SIGI impone otro, se conserva ese y el subpaquete del módulo sigue siendo `certificates`.

Reglas:

- Inyección por constructor con RequiredArgsConstructor.
- Transactional en la capa de servicio; readOnly para consultas.
- Un servicio por agregado.
- Sin lógica de negocio en controllers ni repositories.
- Sin entidades JPA en respuestas HTTP.
- Sin acceso directo a esquemas de otros módulos.
- Sin System.out.println; usar SLF4J.
- Sin CrossOrigin comodín; CORS centralizado.

---

## 5. Nomenclatura

### 5.1 Java

| Elemento | Convención | Ejemplo |
|---|---|---|
| Paquete | Minúsculas | core.service.certificates |
| Clase o interfaz | PascalCase | CertificateService |
| Método o variable | camelCase | findByStatus, certificateId |
| Constante | UPPER_SNAKE | MAX_FILE_SIZE |
| Entidad | Nombre del dominio | Certificate |
| DTO de entrada | Sufijo RequestDTO | CertificateRequestDTO |
| DTO de salida | Sufijo ResponseDTO | CertificateResponseDTO |
| Mapper | Sufijo Mapper | CertificateMapper |
| Repositorio | Sufijo Repository | CertificateRepository |
| Excepción | Sufijo Exception | CertificateNotFoundException |
| Prueba | Sufijo Test | CertificateServiceTest |
| Enum de estado | Sufijo Status | CertificateStatus |

Si el proyecto ya usa el sufijo Entity, se mantiene como deuda técnica, pero no se mezclan estilos.

### 5.2 TypeScript y Angular

| Elemento | Convención | Ejemplo |
|---|---|---|
| Archivo | kebab-case en inglés | certificate-list.component.ts |
| Clase | PascalCase con sufijo | CertificateListComponent |
| Selector | Prefijo app y kebab-case | app-certificate-list |
| Interfaz | PascalCase con sufijo DTO | CertificateDTO |
| Método o variable | camelCase | loadCertificates() |
| Observable | Sufijo $ | certificates$ |
| Servicio | Sufijo Service | CertificateService |
| Guard | Sufijo Guard | CertificateRoleGuard |

### 5.3 Base de datos

| Objeto | Convención | Ejemplo |
|---|---|---|
| Esquema | Fijo institucional | CERTIFICADOS |
| Tabla | Inglés, MAYÚSCULAS, singular | CERTIFICADOS.CERTIFICATE |
| Tabla hija | Entidad y detalle | CERTIFICADOS.CERTIFICATE_DETAIL |
| Secuencia | SEQ y entidad | CERTIFICADOS.SEQ_CERTIFICATE |
| Restricciones | PK, FK, IX o CK y nombre | PK_CERTIFICATE |

Reglas:

- Todas las tablas se referencian con el esquema: `CERTIFICADOS.CERTIFICATE`.
- No se usa PUBLIC; en Oracle el esquema es el usuario `CERTIFICADOS`.
- Sin prefijo de módulo en tablas: el esquema ya identifica al módulo.
- Identificadores en MAYÚSCULAS, sin comillas, sin tildes y sin ñ.
- Sin palabras reservadas.

### 5.4 API y JSON

- Rutas en inglés y en plural: /certificates.
- JSON en camelCase: issueDate, recordStatus.
- Fechas en ISO-8601 con zona horaria.
- Booleanos como true y false.
- Enums en MAYÚSCULAS: "ACTIVE", "REVOKED".
- Las claves de error van en inglés; los valores que ve el usuario van en español.

### 5.5 Encabezado obligatorio de archivos

Todo archivo de código debe iniciar con un comentario de contexto en español, ubicado antes del package, los imports o la primera instrucción del archivo.

El encabezado debe indicar:

- Nombre del archivo.
- Módulo al que pertenece (certificados).
- Qué hace el archivo.
- Una descripción corta de su responsabilidad o contexto.

Reglas:

- Extensión recomendada: de 3 a 5 líneas.
- No repetir el nombre de la clase ni explicar lo obvio.
- Aplica a Java, TypeScript, HTML, SCSS, SQL, scripts y archivos de configuración que admitan comentarios.
- En archivos que no admiten comentarios, como JSON, no se fuerza; su propósito se documenta en el README o en el archivo que lo consume.
- El encabezado se escribe en español porque los comentarios siguen esa convención.
- No incluir secretos, credenciales, datos personales ni información sensible.
- El encabezado se mantiene actualizado si cambia la responsabilidad del archivo.

Ejemplo conceptual para CertificateService.java: archivo CertificateService.java; módulo certificados; qué hace: contiene la lógica de negocio para crear, consultar y revocar certificados; descripción: centraliza las reglas de vigencia, auditoría y validación del módulo.

---

## 6. Reglas del backend

### 6.1 Controllers y DTOs

- Controller: enrutamiento, Valid, ResponseEntity y códigos HTTP.
- 201 al crear, 204 al eliminar, PATCH para transiciones de estado.
- Un DTO por caso de uso: RequestDTO y ResponseDTO.
- Bean Validation en los DTOs.
- Sin lógica de negocio ni relaciones JPA en DTOs.

### 6.2 Services y repositories

- Reglas de negocio, transacciones y orquestación en el servicio.
- Repositorios solo para acceso a datos.
- Consultas derivadas con find, exists o count.
- Consultas complejas con Query y parámetros nombrados.
- Sin concatenación de SQL.

### 6.3 Entities y mappers

- Entity, Table y Column explícitos; tabla con esquema `CERTIFICADOS`.
- Getter, Setter y NoArgsConstructor.
- Prohibido Data, EqualsAndHashCode y ToString en entidades.
- Enums con Enumerated EnumType.STRING.
- MapStruct con componentModel spring.
- Ignorar id y audit al crear o actualizar.
- Sin métodos de mapeo manuales.
- Con Lombok y MapStruct se agrega lombok-mapstruct-binding al procesador.

### 6.4 Errores

Formato único con las claves summary, message y errors. Los valores se muestran al usuario en español.

- 400: validación o regla de negocio.
- 401 y 403: autenticación y autorización.
- 404: recurso no encontrado.
- 409: conflicto o integridad de datos.
- 500: error inesperado.

Reglas:

- Un solo RestControllerAdvice.
- Sin stack traces ni nombres de tablas en la respuesta.
- Detalles técnicos solo en logs.
- Identificador de correlación en errores.

### 6.5 Auditoría y borrado lógico

Campos estándar: createdBy, createdAt, updatedBy, updatedAt y recordStatus.

- recordStatus A para activo e I para inactivo.
- Borrado lógico con I; nunca DELETE físico.
- Las consultas de negocio filtran A.
- El estado de negocio, por ejemplo CertificateStatus, es independiente de recordStatus.
- Opcional: Version para bloqueo optimista.

### 6.6 Seguridad

- OAuth2 y OIDC con WSO2; JWT Bearer.
- Todo endpoint requiere autenticación salvo excepción explícita.
- Roles desde el token, no desde el body.
- Identidad desde SecurityContext, nunca desde un parámetro.
- Autorización con PreAuthorize o configuración central.
- CORS restringido por origen.
- Secretos únicamente en `.env` o en el gestor de secretos del entorno; nunca en código, repositorio, logs ni documentación.
- `.env` no se versiona; `.env.example` sí, con variables y valores de ejemplo sin credenciales reales.
- El frontend no contiene secretos; solo configuración pública en los archivos `environment.*.ts`.
- Aplicar mínimo privilegio y rotar credenciales cuando corresponda.
- Sin tokens ni datos sensibles en logs.

### 6.7 Logs

- SLF4J con logger por clase.
- Mensajes técnicos en inglés.
- ERROR para fallos, WARN para recuperables, INFO para eventos de negocio y DEBUG solo en desarrollo.
- Sin datos personales ni credenciales.

---

## 7. Reglas del frontend

### 7.1 Estructura

- src/
  - app/
    - core/
      - services/
      - guards/
      - interceptors/
      - resolvers/
      - configuration/
      - constants/
    - shared/
      - components/
      - directives/
      - pipes/
      - utilities/
      - interfaces/
    - layout/
      - header/
      - navbar/
      - sidebar/
      - footer/
      - layouts/
    - modules/
      - certificados/
        - components/
        - pages/
        - services/
        - models/
        - interfaces/
        - certificados-routing.module.ts
        - certificados.module.ts
    - app-routing.module.ts
    - app.module.ts

Reglas:

- core: servicios singleton, guards, interceptores, resolvers, configuración y constantes. Sin componentes de negocio.
- shared: componentes, directivas, pipes, utilidades e interfaces genéricas. Sin lógica específica de un módulo.
- layout: header, navbar, sidebar, footer y layouts. Si el módulo se integra a SIGI, se reutiliza el layout institucional.
- modules: cada funcionalidad de negocio es un módulo independiente. Toda nueva funcionalidad se crea en `src/app/modules/<nombre-modulo>/`.
- pages: vistas asociadas a rutas.
- components: componentes reutilizables dentro del módulo.
- models: modelos de dominio o de vista del módulo.
- interfaces: contratos y tipos específicos del módulo. Los genéricos van en shared/interfaces.
- shared no importa de modules.
- Sin dependencias circulares.

### 7.2 Routing

- `src/app/app-routing.module.ts`: solo registra módulos mediante lazy loading; no define rutas internas del negocio.
- `src/app/modules/certificados/certificados-routing.module.ts`: define las rutas internas del módulo.
- Un solo archivo de rutas por módulo.
- Ruta visible: /certificados.
- Rutas con data: breadcrumb y roles.
- Ruta comodín a notFound.

### 7.3 Componentes y servicios

- Componentes pequeños y enfocados.
- OnPush donde sea posible.
- Separar componentes contenedores de presentacionales.
- Sin lógica de negocio compleja en el componente.
- Servicios con providedIn root y retorno Observable tipado.
- Sin any; usar unknown y narrowing.
- Sin suscripciones anidadas; usar async pipe o takeUntilDestroyed.

### 7.4 Formularios

- Reactive Forms obligatorio para formularios de negocio.
- Formularios tipados cuando sea posible.
- Validadores explícitos.
- Mensajes de error en la plantilla y en español.
- Sin ngModel en formularios de negocio.

### 7.5 Guards, interceptores y UI

- AuthGuard para sesión y RoleGuard para autorización.
- Reutilizar guards e interceptores de SIGI si ya existen.
- AuthInterceptor agrega Bearer; ErrorInterceptor normaliza errores.
- PrimeNG como única librería de UI.
- PrimeFlex para layout y PrimeIcons para iconografía.
- Un solo mecanismo de notificación: MessageService y ConfirmationService.
- Textos visibles en español.

### 7.6 Environments

- Un archivo por target: environment.ts, environment.development.ts y environment.prod.ts.
- Sin secretos reales en el repositorio; las credenciales van en el `.env` del backend o en el gestor de secretos.
- Los archivos `environment.*.ts` solo contienen configuración pública y parametrizable.
- URL de API configurable.
- La configuración de SSO se hereda de SIGI cuando el módulo se integra.

---

## 8. Base de datos

- Motor Oracle; esquema `CERTIFICADOS`.
- Referenciar siempre como `CERTIFICADOS.TABLA`.
- Tablas en inglés, MAYÚSCULAS y singular.
- Columnas en inglés y MAYÚSCULAS.
- Sin comillas, sin tildes y sin ñ.
- Sin prefijo de módulo: el esquema ya identifica al módulo.
- Sin acceso directo a esquemas de otros módulos.
- Migraciones con Flyway o Liquibase.
- Nunca modificar una migración ya aplicada.
- Scripts destructivos solo para entornos locales.
- El módulo solo escribe en `CERTIFICADOS`; para leer otros módulos usa API, vista de solo lectura o sinónimo aprobado.
- Sin foreign keys físicas hacia otros esquemas; se validan por contrato o servicio.
- Usuario de aplicación con permisos mínimos.

---

## 9. API REST

- Base: /api/v1.0.
- Prefijo: /private o /public.
- Recurso: /certificates.
- GET lista y detalle; POST crea; PUT actualiza; PATCH cambia estado; DELETE hace borrado lógico.
- Respuestas: DTO directo o lista; errores con summary, message y errors.
- Paginación con page, size y sort.
- Fechas ISO-8601 con zona horaria.
- OpenAPI actualizado.
- Cambios incompatibles crean una nueva versión.

---

## 10. Git y CI

### 10.1 Modelo de ramas

- main: producción, protegida e intocable. Nadie hace push, merge manual ni force push. Solo la automatización de release la actualiza.
- develop: rama de integración y QA. Está protegida y solo recibe cambios por PR.
- Ramas de trabajo: se crean desde develop, una por funcionalidad o corrección.
- Formato: feat/descripcion-corta, fix/descripcion-corta, refactor/descripcion-corta o docs/descripcion-corta.
- Todo PR apunta a develop.
- Después del merge se elimina la rama.
- Hotfix: excepción controlada por el responsable de release; se integra a main y se devuelve a develop.

### 10.2 Pull Requests

- Título con Conventional Commits.
- Descripción: qué, por qué y cómo probar.
- Cambios pequeños y enfocados.
- Un PR no mezcla funcionalidades no relacionadas.
- Requiere CI verde y al menos una aprobación.
- Sin conflictos y con la rama actualizada.
- Squash merge.
- No se permite merge directo a main ni a develop.

### 10.3 Commits

Formato: tipo(scope): descripción.

Tipos: feat, fix, refactor, docs, test, style, perf, build, ci y chore.

Ejemplos:

- feat(certificates): add bulk upload
- fix(certificates): correct expiration date validation
- docs(certificates): document revoke endpoint

Reglas:

- Descripción en inglés e imperativo.
- Sin punto final.
- Máximo 72 caracteres en la primera línea.
- BREAKING CHANGE en el footer cuando aplique.

### 10.4 Pipeline CI genérico

Se ejecuta en cada PR a develop, en cada push a develop y en cada tag de release. Backend y frontend corren en paralelo.

| Etapa | Backend | Frontend | Bloquea el merge |
|---|---|---|---|
| Preparación | JDK 17 y caché de dependencias | Node 20 y caché de npm | Sí |
| Lint y formato | Checkstyle o Spotless | ESLint y Prettier | Sí |
| Compilación | Gradle o Maven | ng build | Sí |
| Pruebas unitarias | JUnit y Mockito | Jasmine o Karma | Sí |
| Pruebas de integración | SpringBootTest; Testcontainers si aplica | No aplica | Sí |
| Seguridad | Escaneo de dependencias | npm audit | Sí, si hay vulnerabilidades altas o críticas |
| Artefacto | JAR | dist | Solo en merge a develop o tag |
| E2E | No aplica | Playwright o Cypress | En develop, main o nightly |

Reglas del pipeline:

- Los checks requeridos deben estar verdes para habilitar el merge.
- La rama debe estar actualizada con develop.
- Cobertura mínima del 80% en servicios y lógica de negocio.
- Sin vulnerabilidades altas o críticas.
- Sin warnings de compilación.
- Secretos en el almacén de secretos del CI, nunca en el repositorio.
- Caché de dependencias para reducir tiempos.
- El pipeline de release solo corre desde develop hacia main y genera el tag vX.Y.Z.
- main y develop tienen branch protection: PR obligatorio, checks requeridos, revisión obligatoria, sin force push y sin push directo.

---

## 11. Pruebas y calidad

- Backend: unitarias de servicios, WebMvcTest para controllers, DataJpaTest para repositories e integración con SpringBootTest.
- Frontend: TestBed para componentes y servicios, HttpTestingController para HTTP y E2E para flujos críticos.
- Casos felices, errores de validación, permisos y bordes.
- Nombres de pruebas descriptivos en inglés.
- ESLint y Prettier en frontend; Checkstyle o Spotless opcional en backend.
- Sin código comentado, sin TODO sin issue y sin warnings.

---

## 12. Documentación

- README por repositorio y por módulo, en inglés.
- ADR para decisiones arquitectónicas en docs/adr/.
- OpenAPI actualizado.
- CHANGELOG por release.
- Todo archivo de código inicia con el encabezado de contexto en español definido en la sección 5.5.
- Comentarios en español solo para explicar el porqué.
- Manuales de usuario en español.

---

## 13. Reglas para agentes de IA

1. Respetar la arquitectura por capas; no saltar Controller → Service → Repository.
2. Generar entidad, DTO, mapper, repository, service, controller y pruebas cuando corresponda.
3. No inventar dependencias ni APIs.
4. Preguntar antes de agregar una dependencia nueva.
5. Usar PrimeNG para UI y JPA/Hibernate para persistencia.
6. Usar MapStruct; no generar mapeos manuales si existe mapper.
7. Usar DTOs; nunca exponer entidades.
8. Usar inyección por constructor y RequiredArgsConstructor.
9. Usar Getter y Setter; no usar Data en entidades.
10. Usar Reactive Forms en formularios de negocio.
11. Implementar auditoría y borrado lógico en entidades de negocio.
12. Manejar errores con el handler global.
13. No incluir secretos ni credenciales.
14. No modificar archivos no relacionados con la tarea.
15. Escribir código, nombres, logs, commits y documentación técnica en inglés.
16. Escribir comentarios y textos de UI en español.
17. Respetar el esquema `CERTIFICADOS` y no acceder a otros esquemas.
18. Entregar código completo y explicar supuestos al finalizar.
19. Incluir el encabezado de contexto en español al inicio de cada archivo, según la sección 5.5.
20. No hardcodear configuración ni secretos; usar `.env`, propiedades o variables de entorno.
21. Aplicar Clean Code, modularidad, parametrización y bajo acoplamiento en cada cambio.

---

## 14. Definition of Done

Una tarea está terminada cuando:

- Respeta la arquitectura por capas.
- Usa DTOs y mapper.
- Tiene validaciones de entrada y de negocio.
- Maneja errores con el handler global.
- Incluye auditoría y borrado lógico si aplica.
- Respeta la seguridad y los roles de SIGI.
- No contiene secretos; la configuración sensible está en `.env` o en el gestor de secretos.
- No hardcodea URLs, credenciales, puertos, límites ni roles.
- Incluye el encabezado de contexto en español en todos los archivos.
- Cumple Clean Code, modularidad y parametrización.
- Cumple la nomenclatura y el idioma.
- Usa el esquema `CERTIFICADOS`.
- Tiene pruebas y pasa lint, compilación y CI.
- Está documentado.
- El PR apunta a develop y sigue Conventional Commits.

---

## 15. Anti-patrones prohibidos

- Controller llamando directamente a Repository.
- Entidad JPA en el controller o en el JSON.
- Data en entidades.
- Autowired en campos.
- Lógica de negocio en controllers o repositories.
- SELECT * en consultas nativas.
- Concatenación de SQL.
- DELETE físico en entidades de negocio.
- Secretos en código, repositorio, logs o documentación.
- Hardcodear URLs, credenciales, puertos, límites, roles o timeouts.
- Archivos sin encabezado de contexto.
- Duplicar lógica o crear clases con múltiples responsabilidades.
- Configuración dispersa o no parametrizable.
- any en TypeScript.
- ngModel en formularios de negocio.
- Suscripciones anidadas.
- Capturar Exception y silenciarla.
- Devolver null en lugar de 404.
- Mezclar standalone y NgModules.
- Introducir una segunda librería de UI.
- Acceder directamente a tablas de otros módulos de SIGI.
- Duplicar autenticación, guards o interceptores de SIGI.
- Hacer push directo a main o develop.

---

## 16. Integración con SIGI y plantilla base

- El proyecto se divide en host de desarrollo y módulo certificados. El host contiene layout, login y seguridad standalone; el módulo contiene `modules/certificados` y el paquete `certificates` del backend.
- Al integrarse a SIGI se reemplaza el host por el shell y la seguridad de SIGI; el módulo no debe depender del layout del host.
- La autenticación se selecciona por configuración: `mock` para desarrollo y `wso2` para el flujo real basado en el proyecto de acuerdos.
- El modo `mock` usa roles simulados `ADMIN`, `INTERNAL_REQUESTER` y `EXTERNAL_REQUESTER`; nunca se habilita en producción.
- El modo `wso2` usa el login institucional, introspección del token y el endpoint de userinfo para obtener nombre, correo y roles del usuario.
- La aplicación no captura ni almacena contraseñas: el formulario de credenciales lo gestiona WSO2 y el backend recibe el token.
- El backend rechaza el arranque si `APP_ENV=production` y el perfil `mock` está activo.
- El frontend de producción usa `environment.prod.ts` con `authMode: 'wso2'`; el desarrollo usa `environment.ts` con `authMode: 'mock'`.
- La base de datos es propia del módulo: esquema `CERTIFICADOS`. No se crean tablas de usuarios ni roles.
- La tabla de ejemplo es `CERTIFICADOS.CERTIFICATE`; su CRUD mínimo existe solo para validar la conexión y el flujo completo.
- Los datos que SIGI proveerá en el futuro se consumen mediante adaptadores o puertos, nunca con acceso directo a otros esquemas.
- Oracle local usa la imagen `gvenzl/oracle-xe:21-slim`; la configuración se toma de `.env` y se documenta en `.env.example`.
- Alternativa local: `gvenzl/oracle-free:slim`; en ese caso se ajusta el servicio a `FREEPDB1` y las variables de `.env`.
- Los secretos, credenciales y cadenas de conexión reales no se versionan.

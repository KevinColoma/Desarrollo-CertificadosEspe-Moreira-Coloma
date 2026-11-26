
# Sistema de Certificados de Investigación ESPE

## Objetivo

Desarrollar un prototipo web funcional para la consulta
de información de investigación y la emisión de
certificados de la Universidad de las Fuerzas Armadas ESPE.

## Tecnologías obligatorias

- Frontend: Angular 17, TypeScript, PrimeNG y SCSS.
- Backend: Java 17, Spring Boot 3 y Gradle.
- Persistencia: Spring Data JPA / Hibernate y Oracle.
- Base de datos: esquema TESIS_ESPE, modelo V2.
- Autenticación: simulación de Mi ESPE en desarrollo.

Conservar la arquitectura y el diseño visual de la plantilla,
salvo que exista una razón técnica justificada para cambiarlos.

## Documentación prioritaria

Antes de implementar funcionalidades, consultar:

1. docs/tesis/estado_actual.md
2. docs/tesis/modelo_v2.dbml
3. database/referencia/esquema_oracle_v2.sql, si existe
4. database/referencia/migracion_v2.sql
5. convenciones.md
6. docs/adr/ADR-001-host-module-boundary.md

docs/tesis/contexto_historico.md es una referencia histórica.
Si contradice el estado actual o el modelo V2, priorizar
los documentos vigentes y señalar la discrepancia.

## Arquitectura

- Mantener la separación frontend/backend.
- Conservar la separación entre host SIGI y módulo certificados.
- Organizar el backend en controller, service,
  repository, dto, mapper y model.
- Mantener la lógica de negocio en la capa de servicios.
- No acoplar las entidades JPA directamente al frontend.
- Usar DTO para los contratos de la API.
- Respetar las convenciones de la plantilla, excepto las
  que contradigan el esquema Oracle existente.
- No renombrar tablas ni columnas de TESIS_ESPE.

## Base de datos: restricciones críticas

- El esquema TESIS_ESPE ya existe y contiene datos.
- No crear ni recrear automáticamente las 17 tablas.
- No ejecutar migraciones Flyway sin aprobación.
- Mantener Hibernate ddl-auto=none.
- No ejecutar scripts de ensayo o carga sin autorización.
- No eliminar ni modificar datos históricos de prueba.
- Utilizar transacciones para las operaciones de emisión.
- Considerar las restricciones existentes PK, FK,
  UNIQUE y CHECK.

## Reglas de certificación

- Cinco categorías: proyectos, libros, publicaciones,
  grupos y redes de investigación.
- Las actividades pueden tener cero o varios proyectos
  asociados, salvo participación directa en proyectos.
- No exigir proyecto liquidado para todas las categorías.
- Cada participación seleccionada produce un certificado.
- Las solicitudes internas no requieren caso administrativo.
- Un caso externo puede contener varias solicitudes.
- Cada solicitud externa se resuelve individualmente.
- El analista puede resolver sin segunda aprobación.
- Conservar el historial de revisiones administrativas.
- No crear solicitudes duplicadas para una participación.
- Las reglas de elegibilidad pendientes son provisionales.

## Director firmante

- Solo puede existir un firmante activo.
- La firma es una imagen almacenada como BLOB.
- Conservar el historial de directores y firmas.
- El certificado referencia al firmante utilizado.
- No sobrescribir firmas históricas.
- No implementar firma electrónica criptográfica por ahora.

## Generación de certificados

- Obtener los datos desde Oracle.
- Generar el PDF a partir de una plantilla.
- Incorporar la imagen del firmante autorizado.
- Ofrecer el PDF para descarga.
- No almacenar el archivo PDF en Oracle.

## Seguridad

- No leer ni compartir archivos .env con secretos.
- Nunca incluir credenciales en el código o Git.
- Validar identidad y permisos en el backend.
- El login mock solo debe utilizarse en desarrollo.
- No confiar en roles enviados por el cliente en producción.
- No activar WSO2 real sin autorización.

## Forma de trabajo

1. Analizar antes de modificar.
2. Proponer cambios estructurales antes de aplicarlos.
3. Implementar un módulo o funcionalidad por tarea.
4. Escribir pruebas para la lógica de negocio.
5. Ejecutar pruebas y comunicar resultados.
6. Mostrar los archivos modificados.
7. Informar de posibles riesgos y decisiones pendientes.
8. Actualizar la documentación del avance.
9. No realizar commits ni operaciones destructivas sin permiso.

Responder y explicar las decisiones en español.


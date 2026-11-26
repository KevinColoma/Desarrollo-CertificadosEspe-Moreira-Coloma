
# Estado actual — Sistema de Certificados ESPE

## Base de datos vigente

- Esquema y propietario: `TESIS_ESPE`
- Servicio Oracle: `xepdb1`; PDB: `XEPDB1` (verificados en DBeaver).
- Motor de desarrollo: Oracle XE 21c
- Compatibilidad prevista: Oracle 19c
- Modelo vigente: [V2, 17 tablas](modelo_v2.dbml)
- Gestión mediante Docker, Portainer y DBeaver

La base ya fue creada y poblada. No debe recrearse
ni modificarse automáticamente.

## Avance del backend — Fase 1 validada

- Configuración común del datasource mediante variables de entorno, sin valores de conexión por defecto.
- Flyway e inicialización SQL deshabilitados. El CRUD del esquema de ejemplo queda inactivo.
- JPA y sus repositorios están desactivados temporalmente, solo para la fase 1. Al incorporar las entidades y los repositorios reales de `TESIS_ESPE`, se retirarán las exclusiones de `HibernateJpaAutoConfiguration` y `JpaRepositoriesAutoConfiguration`. Se mantendrán `spring.jpa.hibernate.ddl-auto=none`, `spring.flyway.enabled=false` y `spring.sql.init.mode=never`, sin modificaciones automáticas en Oracle.
- Verificación local repetida para el cierre: `bash ./gradlew --offline --no-daemon --rerun-tasks test`, cuatro pruebas aprobadas, incluida la comprobación de `mock` y `wso2` con un datasource simulado. Esta ejecución no se conectó a Oracle.
- **Prueba JDBC real aprobada:** `bash ./gradlew oracleReadOnlyTest` terminó con `BUILD SUCCESSFUL` en Oracle XE 21c en Docker, con la cuenta de lectura `TESIS_APP_RO`, el servicio `xepdb1` y la PDB `XEPDB1`. Se verificaron la visibilidad de las 17 tablas de `TESIS_ESPE` y el permiso de consulta sobre `PERSONA` sin recuperar filas.
- Instrucciones de verificación en el [README del backend](../../backend/README.md).
- Evidencia y condiciones de cierre en el [informe de la fase 1](../../cierre_fase_1.md).

## Funcionalidades verificadas en Oracle

- Consultas de docentes y proyectos.
- Consultas de libros y publicaciones.
- Pertenencia a grupos y redes.
- Proyectos asociados a departamentos.
- Registro de solicitudes internas.
- Emisión de certificados internos.
- Casos administrativos con varias solicitudes.
- Asignación de analistas.
- Revisiones y resoluciones administrativas.
- Emisión de certificados externos.
- Resolución de observaciones.
- Cierre de casos administrativos.
- Asociación del certificado con el firmante.

Las pruebas de SQL fueron ejecutadas correctamente
en DBeaver. Esto no implica que estas funcionalidades
ya estén programadas en Spring Boot o Angular.

## Estado administrativo tras los ensayos

- 1 caso administrativo cerrado.
- 4 solicitudes individuales.
- 4 revisiones administrativas.
- 3 certificados emitidos.

Los scripts reservados para la demostración del tutor
todavía no deben ejecutarse.

## Decisiones confirmadas

- Cinco categorías certificables: proyectos, libros,
  publicaciones, grupos y redes de investigación.
- Las actividades no siempre requieren proyecto asociado.
- No todas requieren proyecto liquidado.
- Un certificado por participación seleccionada.
- Login de Mi ESPE simulado.
- Solicitudes internas sin caso administrativo.
- Solicitudes externas agrupadas por caso.
- El analista puede resolver sin segunda aprobación.
- Un único director firmante activo.
- Firma digitalizada almacenada como imagen BLOB.
- Historial de firmantes y versiones de firma.
- PDF generado para descarga, no almacenado en Oracle.
- Departamentos consultados mediante participaciones
  de sus docentes.
- No se agregó estado laboral a persona.

## Pendientes institucionales

- Criterios definitivos de elegibilidad por categoría.
- Definición exacta del contenido de cada certificado.
- Integración real con Mi ESPE.
- Validación de la plantilla institucional del PDF.

No presentar decisiones provisionales como requisitos
institucionales aprobados.

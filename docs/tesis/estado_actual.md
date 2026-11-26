
# Estado actual — Sistema de Certificados ESPE

## Base de datos vigente

- Esquema: TESIS_ESPE
- Motor de desarrollo: Oracle XE 21c
- Compatibilidad prevista: Oracle 19c
- Modelo vigente: V2, 17 tablas
- Gestión mediante Docker, Portainer y DBeaver

La base ya fue creada y poblada. No debe recrearse
ni modificarse automáticamente.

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


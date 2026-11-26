-- TESIS ESPE · 18 · VERIFICACION DE REOBSERVACION Y CIERRE DE CASO
-- SOLO SELECT. Ejecutar cada consulta con Ctrl+Enter en DBeaver.
-- Requiere los ensayos 11, 14 y 17 completados.

-- 18.1 El caso de Lucia debe estar CERRADO con fecha_cierre.
SELECT c.id_caso, c.estado, c.fecha_recepcion, c.fecha_asignacion,
       c.fecha_inicio_atencion, c.fecha_cierre,
       ROUND((CAST(c.fecha_cierre AS DATE) - CAST(c.fecha_recepcion AS DATE))*24,2)
           AS horas_totales_de_atencion
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';
-- Esperado: 1 CERRADO, fecha_cierre no nula, ~72 horas transcurridas.

-- 18.2 Resultado definitivo de las tres solicitudes del caso.
SELECT s.id_solicitud,
       COALESCE(pr.codigo, li.isbn) AS codigo_actividad,
       s.estado, cert.identificador AS certificado,
       COUNT(r.id_revision) AS numero_revisiones
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
JOIN participacion x ON x.id_participacion = s.id_participacion
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN libro li ON li.id_actividad = x.id_actividad
LEFT JOIN certificado cert ON cert.id_solicitud = s.id_solicitud
LEFT JOIN revision_administrativa r ON r.id_solicitud = s.id_solicitud
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
GROUP BY s.id_solicitud, pr.codigo, li.isbn, s.estado, cert.identificador
ORDER BY s.id_solicitud;
-- Esperado: P01 EMITIDA/1 revision/1 certificado;
-- libro SIM-ISBN-002 EMITIDA/2 revisiones/1 certificado;
-- P03 DENEGADA/1 revision/0 certificados.

-- 18.3 Historial completo de revisiones de la solicitud del libro.
SELECT s.id_solicitud, r.id_revision, r.fecha_revision,
       r.resolucion, r.motivo,
       a.nombres || ' ' || a.apellidos AS analista
FROM persona p
JOIN solicitud_certificado s ON s.id_persona = p.id_persona
JOIN participacion x ON x.id_participacion = s.id_participacion
JOIN libro li ON li.id_actividad = x.id_actividad
JOIN revision_administrativa r ON r.id_solicitud = s.id_solicitud
JOIN persona a ON a.id_persona = r.id_analista
WHERE p.cedula = 'SIM-V2-002'
  AND li.isbn = 'SIM-ISBN-002'
ORDER BY r.fecha_revision, r.id_revision;
-- Esperado: 2 revisiones, una OBSERVAR y una EMITIR.

-- 18.4 Conteos acumulados de los TRES ensayos (11, 14, 17).
SELECT 'CASO_ADMINISTRATIVO' AS tabla, COUNT(*) AS registros FROM caso_administrativo
UNION ALL SELECT 'SOLICITUD_CERTIFICADO', COUNT(*) FROM solicitud_certificado
UNION ALL SELECT 'REVISION_ADMINISTRATIVA', COUNT(*) FROM revision_administrativa
UNION ALL SELECT 'CERTIFICADO', COUNT(*) FROM certificado;
-- Esperado: 1 caso, 4 solicitudes, 4 revisiones y 3 certificados.

-- 18.5 Ninguna solicitud pendiente dentro del caso cerrado.
SELECT COUNT(*) AS solicitudes_pendientes
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
  AND s.estado NOT IN ('EMITIDA','DENEGADA','CERRADA_SIN_EMISION');
-- Esperado: 0.

-- 18.6 Verificar el firmante historico y el BLOB de las firmas utilizadas.
SELECT cert.identificador, cert.fecha_emision,
       solicitante.nombres || ' ' || solicitante.apellidos AS solicitante,
       firmante.nombres || ' ' || firmante.apellidos AS firmante,
       d.id_director_firmante, d.cargo,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM certificado cert
JOIN solicitud_certificado s ON s.id_solicitud = cert.id_solicitud
JOIN persona solicitante ON solicitante.id_persona = s.id_persona
JOIN director_firmante d ON d.id_director_firmante = cert.id_director_firmante
JOIN persona firmante ON firmante.id_persona = d.id_persona
ORDER BY cert.fecha_emision, cert.id_certificado;
-- Esperado: 3 certificados, cada uno con firma de imagen y firmante registrados.

-- 18.7 Controles de coherencia basica: todos deben retornar 0.
SELECT 'CERTIFICADO_CON_ESTADO_NO_EMITIDA' AS control, COUNT(*) AS total
FROM certificado ce JOIN solicitud_certificado s ON s.id_solicitud = ce.id_solicitud
WHERE s.estado <> 'EMITIDA'
UNION ALL
SELECT 'CASO_CERRADO_CON_SOLICITUD_PENDIENTE', COUNT(*)
FROM caso_administrativo c JOIN solicitud_certificado s ON s.id_caso = c.id_caso
WHERE c.estado = 'CERRADO'
  AND s.estado NOT IN ('EMITIDA','DENEGADA','CERRADA_SIN_EMISION')
UNION ALL
SELECT 'SOLICITUD_EXTERNA_DE_OTRA_PERSONA', COUNT(*)
FROM caso_administrativo c JOIN solicitud_certificado s ON s.id_caso = c.id_caso
WHERE s.id_persona <> c.id_persona_solicitante;

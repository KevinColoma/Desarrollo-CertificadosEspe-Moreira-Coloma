-- TESIS ESPE · 16 · PREPARACION PARA RESOLVER OBSERVACION Y CERRAR CASO
-- SOLO SELECT. No modifica datos. Ejecutar cada consulta con Ctrl+Enter.
-- Requiere los ensayos 11 (interno) y 14 (externo) ya realizados.
-- Todo es SIMULACION; la aclaracion administrativa no implica una regla oficial ESPE.

-- 16.1 Confirmar esquema.
SELECT SYS_CONTEXT('USERENV', 'SESSION_USER') AS usuario,
       SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') AS esquema
FROM dual;
-- Esperado: TESIS_ESPE en ambos campos.

-- 16.2 Localizar el caso de Lucia y verificar que permanezca abierto.
SELECT c.id_caso, c.estado, c.fecha_recepcion, c.fecha_inicio_atencion,
       c.fecha_cierre, c.id_analista
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';
-- Esperado: 1 caso, estado EN_REVISION, fecha_cierre NULL.

-- 16.3 Revisar las solicitudes del caso; solo el libro sigue OBSERVADA.
SELECT s.id_solicitud, s.estado, 
       COALESCE(pr.codigo, li.isbn) AS codigo_destino,
       CASE WHEN x.id_proyecto IS NOT NULL THEN 'PROYECTO' ELSE a.categoria END AS categoria,
       (SELECT COUNT(*) FROM revision_administrativa r
        WHERE r.id_solicitud = s.id_solicitud) AS total_revisiones,
       (SELECT COUNT(*) FROM certificado ce
        WHERE ce.id_solicitud = s.id_solicitud) AS total_certificados
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
JOIN participacion x ON x.id_participacion = s.id_participacion
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
LEFT JOIN libro li ON li.id_actividad = a.id_actividad
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
ORDER BY s.id_solicitud;
-- Esperado: P01 EMITIDA/1 revision/1 certificado,
-- SIM-ISBN-002 OBSERVADA/1 revision/0 certificados,
-- P03 DENEGADA/1 revision/0 certificados.

-- 16.4 Revisar el motivo de la observacion del libro.
SELECT s.id_solicitud, s.estado, li.isbn, r.resolucion,
       r.fecha_revision, r.motivo
FROM persona p
JOIN solicitud_certificado s ON s.id_persona = p.id_persona
JOIN participacion x ON x.id_participacion = s.id_participacion
JOIN libro li ON li.id_actividad = x.id_actividad
JOIN revision_administrativa r ON r.id_solicitud = s.id_solicitud
WHERE p.cedula = 'SIM-V2-002'
  AND li.isbn = 'SIM-ISBN-002'
  AND s.estado = 'OBSERVADA'
ORDER BY r.fecha_revision, r.id_revision;
-- Esperado: una revision OBSERVAR.

-- 16.5 Firmante autorizado y con imagen.
SELECT d.id_director_firmante, p.nombres, p.apellidos, d.cargo,
       d.estado, d.tipo_archivo,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM director_firmante d
JOIN persona p ON p.id_persona = d.id_persona
WHERE d.estado = 'ACTIVO'
  AND d.fecha_inicio_vigencia <= SYSDATE
  AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
  AND d.tipo_archivo IN ('image/png', 'image/jpeg')
  AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;
-- Esperado: una fila, Fernando.

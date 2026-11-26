-- TESIS ESPE · 15 · VERIFICACION DEL ENSAYO EXTERNO V2
-- SOLO SELECT. Ejecutar individualmente con Ctrl+Enter en DBeaver.
-- Requiere el ensayo interno 11 y el ensayo externo 14 ya completados.

-- 15.1 Estado y actores del caso externo de Lucia.
-- Esperado: 1 caso en EN_REVISION y FECHA_CIERRE NULL.
SELECT c.id_caso, c.asunto, c.estado,
       solicitante.nombres || ' ' || solicitante.apellidos AS solicitante,
       analista.nombres || ' ' || analista.apellidos AS analista,
       asignador.nombres || ' ' || asignador.apellidos AS asignador,
       c.fecha_recepcion, c.fecha_asignacion,
       c.fecha_inicio_atencion, c.fecha_cierre
FROM caso_administrativo c
JOIN persona solicitante ON solicitante.id_persona = c.id_persona_solicitante
LEFT JOIN persona analista ON analista.id_persona = c.id_analista
LEFT JOIN persona asignador ON asignador.id_persona = c.id_asignador
WHERE solicitante.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';

-- 15.2 Resumen de las tres solicitudes y sus resultados individuales.
-- Esperado: 3 filas, una EMITIDA, una OBSERVADA y una DENEGADA.
-- Solo EMITIDA tiene certificado.
SELECT c.id_caso, s.id_solicitud,
       CASE WHEN pr.id_proyecto IS NOT NULL THEN 'PROYECTO' ELSE a.categoria END AS categoria,
       COALESCE(pr.codigo, li.isbn) AS codigo,
       COALESCE(pr.nombre, a.nombre) AS actividad,
       s.estado AS estado_solicitud,
       r.resolucion AS resolucion_analista,
       r.motivo,
       cert.id_certificado, cert.identificador
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
JOIN participacion x ON x.id_participacion = s.id_participacion
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
LEFT JOIN libro li ON li.id_actividad = a.id_actividad
LEFT JOIN revision_administrativa r ON r.id_solicitud = s.id_solicitud
LEFT JOIN certificado cert ON cert.id_solicitud = s.id_solicitud
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
ORDER BY s.id_solicitud;

-- 15.3 Validar que un mismo caso contiene tres resultados distintos.
SELECT s.estado, COUNT(*) AS cantidad
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
GROUP BY s.estado ORDER BY s.estado;

-- 15.4 Verificar los conteos totales despues de SOLO los dos ensayos (11 y 14).
-- Esperado: 1 caso, 4 solicitudes, 3 revisiones, 2 certificados.
SELECT 'CASO_ADMINISTRATIVO' AS tabla, COUNT(*) AS registros FROM caso_administrativo
UNION ALL SELECT 'SOLICITUD_CERTIFICADO', COUNT(*) FROM solicitud_certificado
UNION ALL SELECT 'REVISION_ADMINISTRATIVA', COUNT(*) FROM revision_administrativa
UNION ALL SELECT 'CERTIFICADO', COUNT(*) FROM certificado;

-- 15.5 El certificado externo usa el firmante vigente al emitir.
-- Esperado: 1 fila, con bytes_firma > 0.
SELECT c.id_caso, cert.identificador, cert.fecha_emision,
       d.id_director_firmante, d.cargo, d.tipo_archivo,
       p_firma.nombres || ' ' || p_firma.apellidos AS firmante,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
JOIN certificado cert ON cert.id_solicitud = s.id_solicitud
JOIN director_firmante d ON d.id_director_firmante = cert.id_director_firmante
JOIN persona p_firma ON p_firma.id_persona = d.id_persona
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';

-- 15.6 Tiempos de atencion en horas (fechas simuladas para la prueba).
SELECT c.id_caso,
       ROUND((CAST(c.fecha_asignacion AS DATE)-CAST(c.fecha_recepcion AS DATE))*24,2)
           AS horas_para_asignar,
       ROUND((CAST(c.fecha_inicio_atencion AS DATE)-CAST(c.fecha_asignacion AS DATE))*24,2)
           AS horas_para_iniciar_atencion,
       ROUND((CAST(LOCALTIMESTAMP AS DATE)-CAST(c.fecha_recepcion AS DATE))*24,2)
           AS horas_transcurridas_desde_recepcion
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';
-- Esperado: aproximadamente 24h, 24h y 72h respectivamente.

-- 15.7 Inconsistencias que NO deberían existir.
-- Esperado: 0 en las tres categorias.
SELECT 'SOLICITANTE_DISTINTO_DEL_CASO' AS control, COUNT(*) AS inconsistencias
FROM solicitud_certificado s
JOIN caso_administrativo c ON c.id_caso = s.id_caso
WHERE s.id_persona <> c.id_persona_solicitante
UNION ALL
SELECT 'CERTIFICADO_NO_EMITIDO', COUNT(*)
FROM certificado cert JOIN solicitud_certificado s ON s.id_solicitud = cert.id_solicitud
WHERE s.estado <> 'EMITIDA'
UNION ALL
SELECT 'OBSERVADA_O_DENEGADA_CON_CERTIFICADO', COUNT(*)
FROM certificado cert JOIN solicitud_certificado s ON s.id_solicitud = cert.id_solicitud
WHERE s.estado IN ('OBSERVADA','DENEGADA');

-- 15.8 Solicitud observada que sigue pendiente: motivo, responsable y caso.
SELECT c.id_caso, s.id_solicitud, s.estado, r.resolucion, r.motivo,
       analista.nombres || ' ' || analista.apellidos AS responsable
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
JOIN solicitud_certificado s ON s.id_caso = c.id_caso
JOIN revision_administrativa r ON r.id_solicitud = s.id_solicitud
JOIN persona analista ON analista.id_persona = r.id_analista
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
  AND s.estado = 'OBSERVADA';

-- TESIS ESPE · 12 · VERIFICACION DEL ENSAYO INTERNO V2
-- Todas las sentencias son SELECT: ejecutar individualmente en DBeaver.

-- 12.1 Una fila: seguimiento completo de la emision para Carlos / P01.
SELECT p.cedula,
       p.nombres || ' ' || p.apellidos AS docente,
       pr.codigo AS proyecto_codigo,
       pr.nombre AS proyecto,
       x.estado AS participacion_estado,
       s.id_solicitud,
       s.estado AS solicitud_estado,
       s.id_caso,
       s.fecha_solicitud,
       c.id_certificado,
       c.identificador,
       c.fecha_emision,
       pf.nombres || ' ' || pf.apellidos AS director_firmante,
       d.cargo AS cargo_firmante,
       d.tipo_archivo,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM solicitud_certificado s
JOIN persona p ON p.id_persona = s.id_persona
JOIN participacion x ON x.id_participacion = s.id_participacion
JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
JOIN certificado c ON c.id_solicitud = s.id_solicitud
JOIN director_firmante d ON d.id_director_firmante = c.id_director_firmante
JOIN persona pf ON pf.id_persona = d.id_persona
WHERE p.cedula = 'SIM-V2-001'
  AND pr.codigo = 'SIM-V2-P01';

-- 12.2 Conteos previstos despues del PRIMER ensayo exitoso:
-- 0 casos, 1 solicitud, 0 revisiones, 1 certificado.
SELECT 'CASO_ADMINISTRATIVO' AS tabla, COUNT(*) AS registros FROM caso_administrativo
UNION ALL
SELECT 'SOLICITUD_CERTIFICADO', COUNT(*) FROM solicitud_certificado
UNION ALL
SELECT 'REVISION_ADMINISTRATIVA', COUNT(*) FROM revision_administrativa
UNION ALL
SELECT 'CERTIFICADO', COUNT(*) FROM certificado;

-- 12.3 Confirmar que no se ha registrado un certificado sin solicitud emitida.
-- Resultado previsto: 0 inconsistencias.
SELECT COUNT(*) AS inconsistencias
FROM certificado c
JOIN solicitud_certificado s ON s.id_solicitud = c.id_solicitud
WHERE s.estado <> 'EMITIDA';

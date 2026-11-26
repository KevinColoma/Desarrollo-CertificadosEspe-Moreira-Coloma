-- TESIS ESPE · 13 · PREPARACION DEL ENSAYO EXTERNO V2
-- SOLO SELECT: ejecutar una consulta a la vez con Ctrl+Enter en DBeaver.
-- Datos ficticios: Lucia Mendez Demo (SIM-V2-002).
-- Requiere esquema V2, carga 07 y ensayo interno 11 ejecutados.
-- No supone que los estados o las resoluciones del ensayo sean politicas institucionales.

-- 13.1 Esquema de trabajo y resumen del punto de partida.
SELECT SYS_CONTEXT('USERENV','SESSION_USER') AS usuario,
       SYS_CONTEXT('USERENV','CURRENT_SCHEMA') AS esquema
FROM dual;

SELECT 'CASO_ADMINISTRATIVO' AS tabla, COUNT(*) AS registros FROM caso_administrativo
UNION ALL SELECT 'SOLICITUD_CERTIFICADO', COUNT(*) FROM solicitud_certificado
UNION ALL SELECT 'REVISION_ADMINISTRATIVA', COUNT(*) FROM revision_administrativa
UNION ALL SELECT 'CERTIFICADO', COUNT(*) FROM certificado;
-- Si solo ejecutaste 11: 0 casos, 1 solicitud, 0 revisiones y 1 certificado.

-- 13.2 Participaciones exactas reservadas para este ensayo externo.
-- Resultado esperado: tres filas. Dos proyectos y un libro.
SELECT p.cedula,
       p.nombres || ' ' || p.apellidos AS solicitante,
       x.id_participacion,
       CASE WHEN pr.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END AS categoria,
       COALESCE(pr.codigo, li.isbn) AS codigo,
       COALESCE(pr.nombre, a.nombre) AS actividad,
       x.estado AS estado_participacion,
       pr.estado AS estado_proyecto
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
LEFT JOIN libro li ON li.id_actividad = a.id_actividad
WHERE p.cedula = 'SIM-V2-002'
  AND (pr.codigo IN ('SIM-V2-P01','SIM-V2-P03')
       OR li.isbn = 'SIM-ISBN-002')
ORDER BY categoria, codigo;
-- P01: LIQUIDADO / COMPLETADA; P03: EN_CIERRE / COMPLETADA;
-- SIM-ISBN-002: LIBRO / COMPLETADA.

-- 13.3 Actores administrativos autorizados en los datos de prueba.
-- Resultado esperado: Paula ANALISTA, Fernando DIRECTOR_INVESTIGACION.
SELECT p.cedula, p.nombres || ' ' || p.apellidos AS persona,
       r.nombre AS rol
FROM persona p
JOIN persona_rol pr ON pr.id_persona = p.id_persona
JOIN rol r ON r.id_rol = pr.id_rol
WHERE (p.cedula = 'SIM-V2-012' AND r.nombre = 'ANALISTA')
   OR (p.cedula = 'SIM-V2-015' AND r.nombre = 'DIRECTOR_INVESTIGACION')
ORDER BY rol;

-- 13.4 Una sola version del firmante vigente, que en este ensayo es Fernando.
SELECT p.cedula, p.nombres || ' ' || p.apellidos AS firmante,
       d.id_director_firmante, d.estado, d.tipo_archivo,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM director_firmante d
JOIN persona p ON p.id_persona = d.id_persona
WHERE d.estado = 'ACTIVO'
  AND d.fecha_inicio_vigencia <= SYSDATE
  AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
  AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;

-- 13.5 NO debe existir una solicitud previa para las tres participaciones.
SELECT COUNT(*) AS solicitudes_previas_en_los_tres_destinos
FROM solicitud_certificado s
JOIN persona p ON p.id_persona = s.id_persona
JOIN participacion x ON x.id_participacion = s.id_participacion
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN libro li ON li.id_actividad = x.id_actividad
WHERE p.cedula = 'SIM-V2-002'
  AND (pr.codigo IN ('SIM-V2-P01','SIM-V2-P03')
       OR li.isbn = 'SIM-ISBN-002');
-- Esperado: 0.

-- 13.6 NO debe existir el caso específico del ensayo.
SELECT COUNT(*) AS casos_previos_del_ensayo
FROM caso_administrativo c
JOIN persona p ON p.id_persona = c.id_persona_solicitante
WHERE p.cedula = 'SIM-V2-002'
  AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';
-- Esperado: 0.

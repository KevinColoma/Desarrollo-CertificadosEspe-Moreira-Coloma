-- TESIS ESPE · 10 · PREPARACION DEL ENSAYO INTERNO V2
-- Todas las sentencias son SELECT. Ejecutar una a una con Ctrl + Enter.
-- Caso ficticio reservado para ensayo: Carlos Andrade Demo / proyecto SIM-V2-P01.
-- No representa autenticacion real ni una politica institucional de elegibilidad.

-- 10.1 Comprobar el usuario/esquema.
SELECT SYS_CONTEXT('USERENV', 'SESSION_USER') AS usuario,
       SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') AS esquema
FROM dual;

-- 10.2 Verificar exactamente la participacion elegida.
-- Resultado previsto: UNA fila, estado_participacion=COMPLETADA,
-- estado_proyecto=LIQUIDADO, funciones Director e Investigador.
SELECT p.id_persona,
       p.cedula,
       p.nombres || ' ' || p.apellidos AS docente,
       x.id_participacion,
       x.estado AS estado_participacion,
       pr.id_proyecto,
       pr.codigo AS codigo_proyecto,
       pr.nombre AS proyecto,
       pr.estado AS estado_proyecto,
       (SELECT LISTAGG(pf.funcion, ', ') WITHIN GROUP (ORDER BY pf.funcion)
          FROM participacion_funcion pf
         WHERE pf.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
WHERE p.cedula = 'SIM-V2-001'
  AND pr.codigo = 'SIM-V2-P01';

-- 10.3 Debe existir UNA firma valida y vigente.
SELECT d.id_director_firmante,
       p.nombres || ' ' || p.apellidos AS firmante,
       d.cargo,
       d.estado,
       d.tipo_archivo,
       d.fecha_inicio_vigencia,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM director_firmante d
JOIN persona p ON p.id_persona = d.id_persona
WHERE d.estado = 'ACTIVO'
  AND d.fecha_inicio_vigencia <= SYSDATE
  AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
  AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;

-- 10.4 Debe devolver CERO: no ensayar sobre una participacion ya solicitada.
SELECT COUNT(*) AS solicitudes_previas
FROM solicitud_certificado s
JOIN persona p ON p.id_persona = s.id_persona
JOIN participacion x ON x.id_participacion = s.id_participacion
JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
WHERE p.cedula = 'SIM-V2-001'
  AND pr.codigo = 'SIM-V2-P01';

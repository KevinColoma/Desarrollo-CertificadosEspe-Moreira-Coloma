-- ============================================================================
-- TESIS ESPE - 09 CONSULTAS FUNCIONALES DE INVESTIGACION, MODELO V2
-- ============================================================================
-- Motor: Oracle Database 19c / XE 21c | Esquema: TESIS_ESPE
-- Dependencias: migracion 06 y carga 07 verificadas con script 08.
-- SOLO LECTURA: este archivo contiene SELECT. No crea ni modifica registros.
-- Los ejemplos SIM-V2-* / SIM-G* / SIM-V2-P* son EXCLUSIVAMENTE FICTICIOS.
-- Cada consulta puede ejecutarse por separado con Ctrl + Enter en DBeaver.
-- Reemplazar literales de prueba para buscar a otra persona/proyecto/grupo.
--
-- ADVERTENCIAS DE INTERPRETACION:
-- - Los proyectos por departamento son aquellos con participantes directos de
--   ese departamento. NO representan adscripcion oficial del proyecto.
-- - Una actividad puede tener cero o varios proyectos relacionados.
-- - Las funciones se agregan por participacion para evitar duplicar filas.
-- - Los estados se INFORMAN, no certifican elegibilidad institucional.
-- - La simulacion de Mi ESPE no valida credenciales en estas consultas.
-- - Los datos de casos/solicitudes/certificados permanecen vacios hasta la
--   siguiente fase del proyecto.
-- ============================================================================

-- BLOQUE A. DOCENTES Y PARTICIPACIONES (6 consultas)

-- A01. Buscar un docente por identificador.
-- Para la demostracion: SIM-V2-001 = Carlos Andrade Demo.
SELECT p.id_persona, p.cedula, p.id_docente, p.nombres, p.apellidos,
       p.correo, p.departamento
FROM persona p
WHERE p.cedula = 'SIM-V2-001';

-- A02. Distribucion de personas por departamento (incluye sin departamento).
SELECT NVL(p.departamento, 'SIN DEPARTAMENTO') AS departamento,
       COUNT(*) AS total_personas
FROM persona p
GROUP BY NVL(p.departamento, 'SIN DEPARTAMENTO')
ORDER BY total_personas DESC, departamento;

-- A03. Roles asignados a una persona (incluye casos sin rol).
SELECT p.cedula, p.nombres || ' ' || p.apellidos AS persona,
       NVL(r.nombre, 'SIN ROL ASIGNADO') AS rol
FROM persona p
LEFT JOIN persona_rol pr ON pr.id_persona = p.id_persona
LEFT JOIN rol r ON r.id_rol = pr.id_rol
WHERE p.cedula = 'SIM-V2-001'
ORDER BY r.nombre;

-- A04. Resumen del numero de participaciones por categoria para un docente.
-- Cuenta participaciones, no el numero de roles de cada participacion.
SELECT CASE WHEN x.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END AS categoria,
       COUNT(*) AS total_participaciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
WHERE p.cedula = 'SIM-V2-001'
GROUP BY CASE WHEN x.id_proyecto IS NOT NULL THEN 'PROYECTO'
              ELSE a.categoria END
ORDER BY categoria;

-- A05. Portafolio unificado: proyectos y actividades de un docente.
-- LISTAGG esta en subconsulta para evitar repetir participaciones con dos funciones.
-- Con la carga 07, Carlos tiene 10 participaciones (3+2+2+2+1).
SELECT x.id_participacion,
       CASE WHEN x.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END AS categoria,
       COALESCE(pr.nombre, a.nombre) AS nombre,
       x.estado AS estado_participacion,
       x.fecha_inicio_participacion,
       x.fecha_fin_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
WHERE p.cedula = 'SIM-V2-001'
ORDER BY categoria, nombre, x.fecha_inicio_participacion;

-- A06. Personas que aun no tienen ninguna participacion registrada.
SELECT p.id_persona, p.cedula, p.nombres, p.apellidos, p.departamento
FROM persona p
WHERE NOT EXISTS (
    SELECT 1 FROM participacion x WHERE x.id_persona = p.id_persona
)
ORDER BY p.cedula;

-- BLOQUE B. PROYECTOS Y DEPARTAMENTOS (7 consultas)

-- B07. Distribucion de proyectos por estado institucional.
SELECT pr.estado AS estado_proyecto, COUNT(*) AS total_proyectos
FROM proyecto_investigacion pr
GROUP BY pr.estado
ORDER BY total_proyectos DESC, estado_proyecto;

-- B08. ¿Cuantos proyectos distintos tienen participantes en cada departamento?
-- NO indica a que departamento esta formalmente adscrito cada proyecto.
SELECT p.departamento,
       COUNT(DISTINCT x.id_proyecto) AS proyectos_con_participantes
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
WHERE x.id_proyecto IS NOT NULL
  AND p.departamento IS NOT NULL
GROUP BY p.departamento
ORDER BY proyectos_con_participantes DESC, p.departamento;

-- B09. Detalle de proyectos con participantes en cada departamento.
-- DISTINCT evita repetir el proyecto cuando hay varios docentes del area.
SELECT DISTINCT p.departamento, pr.codigo AS codigo_proyecto,
       pr.nombre AS proyecto, pr.estado AS estado_proyecto
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
WHERE p.departamento IS NOT NULL
ORDER BY p.departamento, pr.codigo;

-- B10. Integrantes y funciones de un proyecto concreto.
SELECT pr.codigo, pr.nombre AS proyecto,
       p.cedula, p.nombres || ' ' || p.apellidos AS participante,
       p.departamento, x.estado AS estado_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM proyecto_investigacion pr
JOIN participacion x ON x.id_proyecto = pr.id_proyecto
JOIN persona p ON p.id_persona = x.id_persona
WHERE pr.codigo = 'SIM-V2-P01'
ORDER BY participante;

-- B11. Proyectos interdisciplinarios: docentes de dos o mas departamentos.
SELECT pr.codigo, pr.nombre,
       COUNT(DISTINCT p.departamento) AS departamentos_representados,
       COUNT(DISTINCT p.id_persona) AS docentes_registrados
FROM proyecto_investigacion pr
JOIN participacion x ON x.id_proyecto = pr.id_proyecto
JOIN persona p ON p.id_persona = x.id_persona
WHERE p.departamento IS NOT NULL
GROUP BY pr.id_proyecto, pr.codigo, pr.nombre
HAVING COUNT(DISTINCT p.departamento) >= 2
ORDER BY departamentos_representados DESC, pr.codigo;

-- B12. Proyectos sin participaciones directas registradas.
SELECT pr.id_proyecto, pr.codigo, pr.nombre, pr.estado
FROM proyecto_investigacion pr
WHERE NOT EXISTS (
    SELECT 1 FROM participacion x WHERE x.id_proyecto = pr.id_proyecto
)
ORDER BY pr.codigo;

-- B13. Numero de participaciones con funciones Director e Integrante.
-- Las funciones no son estados de proyecto ni cargos del director firmante.
SELECT pr.codigo, pr.nombre,
       COUNT(DISTINCT x.id_persona) AS personas_participantes,
       COUNT(DISTINCT CASE WHEN UPPER(f.funcion) = 'DIRECTOR'
                           THEN x.id_participacion END) AS participaciones_director,
       COUNT(DISTINCT CASE WHEN UPPER(f.funcion) = 'INTEGRANTE'
                           THEN x.id_participacion END) AS participaciones_integrante
FROM proyecto_investigacion pr
LEFT JOIN participacion x ON x.id_proyecto = pr.id_proyecto
LEFT JOIN participacion_funcion f ON f.id_participacion = x.id_participacion
GROUP BY pr.id_proyecto, pr.codigo, pr.nombre
ORDER BY pr.codigo;

-- BLOQUE C. LIBROS, PUBLICACIONES, GRUPOS Y REDES (12 consultas)

-- C14. Libros de un docente y su funcion (autor, coautor, editor, etc.).
SELECT a.nombre AS libro, l.isbn, l.editorial, l.fecha_publicacion,
       x.estado AS estado_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
JOIN libro l ON l.id_actividad = a.id_actividad
WHERE p.cedula = 'SIM-V2-001'
ORDER BY l.fecha_publicacion, a.nombre;

-- C15. Todos los libros con cantidad de personas participantes registradas.
SELECT a.nombre AS libro, l.isbn,
       COUNT(DISTINCT x.id_persona) AS personas_participantes
FROM libro l
JOIN actividad_certificable a ON a.id_actividad = l.id_actividad
LEFT JOIN participacion x ON x.id_actividad = a.id_actividad
GROUP BY l.id_libro, a.nombre, l.isbn
ORDER BY personas_participantes DESC, a.nombre;

-- C16. Publicaciones de un docente con metadatos bibliometricos disponibles.
-- SJR, cuartil y H_INDEX son atributos registrados para la revista.
SELECT a.nombre AS publicacion, u.revista, u.doi, u.fecha_publicacion,
       u.sjr, u.cuartil, u.h_index,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN publicacion u ON u.id_actividad = x.id_actividad
JOIN actividad_certificable a ON a.id_actividad = u.id_actividad
WHERE p.cedula = 'SIM-V2-001'
ORDER BY u.fecha_publicacion, a.nombre;

-- C17. Distribucion de publicaciones por cuartil, incluyendo nulos.
SELECT NVL(u.cuartil, 'SIN DATO') AS cuartil,
       COUNT(*) AS total_publicaciones
FROM publicacion u
GROUP BY NVL(u.cuartil, 'SIN DATO')
ORDER BY cuartil;

-- C18. Publicaciones y proyectos con los que se relacionan.
-- Una publicacion relacionada con dos proyectos aparece en dos filas.
SELECT a.nombre AS publicacion, u.doi,
       pr.codigo AS codigo_proyecto, pr.nombre AS proyecto,
       pr.estado AS estado_proyecto
FROM publicacion u
JOIN actividad_certificable a ON a.id_actividad = u.id_actividad
LEFT JOIN actividad_proyecto ap ON ap.id_actividad = a.id_actividad
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = ap.id_proyecto
ORDER BY a.nombre, pr.codigo;

-- C19. Actividades que no tienen ningun proyecto asociado (caso valido).
SELECT a.categoria, a.nombre, a.id_actividad
FROM actividad_certificable a
WHERE NOT EXISTS (
    SELECT 1 FROM actividad_proyecto ap WHERE ap.id_actividad = a.id_actividad
)
ORDER BY a.categoria, a.nombre;

-- C20. Cantidad de proyectos asociados a cada actividad (incluye cero).
SELECT a.categoria, a.nombre,
       COUNT(ap.id_proyecto) AS proyectos_asociados
FROM actividad_certificable a
LEFT JOIN actividad_proyecto ap ON ap.id_actividad = a.id_actividad
GROUP BY a.id_actividad, a.categoria, a.nombre
ORDER BY a.categoria, a.nombre;

-- C21. Grupos de Carlos: una fila por participacion, funciones concatenadas.
-- Para Carlos: dos grupos. En uno de ellos tiene dos funciones.
SELECT a.nombre AS grupo, g.codigo, g.estado_institucional,
       x.estado AS estado_participacion,
       x.fecha_inicio_participacion, x.fecha_fin_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN grupo_investigacion g ON g.id_actividad = x.id_actividad
JOIN actividad_certificable a ON a.id_actividad = g.id_actividad
WHERE p.cedula = 'SIM-V2-001'
ORDER BY a.nombre, x.fecha_inicio_participacion;

-- C22. Integrantes y periodos del grupo de Inteligencia Artificial y Datos.
-- Se muestran periodos individuales: un reingreso puede originar dos filas.
SELECT g.codigo, a.nombre AS grupo,
       p.cedula, p.nombres || ' ' || p.apellidos AS participante,
       x.estado, x.fecha_inicio_participacion, x.fecha_fin_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM grupo_investigacion g
JOIN actividad_certificable a ON a.id_actividad = g.id_actividad
JOIN participacion x ON x.id_actividad = a.id_actividad
JOIN persona p ON p.id_persona = x.id_persona
WHERE g.codigo = 'SIM-G01'
ORDER BY participante, x.fecha_inicio_participacion;

-- C23. Reingresos de un docente al mismo grupo en periodos distintos.
-- Mateo Vega Demo tiene dos participaciones diferentes en SIM-G01.
SELECT p.cedula, a.nombre AS grupo,
       x.id_participacion, x.estado,
       x.fecha_inicio_participacion, x.fecha_fin_participacion
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN grupo_investigacion g ON g.id_actividad = x.id_actividad
JOIN actividad_certificable a ON a.id_actividad = g.id_actividad
WHERE p.cedula = 'SIM-V2-003' AND g.codigo = 'SIM-G01'
ORDER BY x.fecha_inicio_participacion;

-- C24. Redes de investigacion: alcance y numero de personas registradas.
SELECT a.nombre AS red, r.alcance, r.estado_institucional,
       COUNT(DISTINCT x.id_persona) AS personas_registradas
FROM red_investigacion r
JOIN actividad_certificable a ON a.id_actividad = r.id_actividad
LEFT JOIN participacion x ON x.id_actividad = a.id_actividad
GROUP BY r.id_red, a.nombre, r.alcance, r.estado_institucional
ORDER BY a.nombre;

-- C25. Redes a las que esta vinculado un docente.
SELECT a.nombre AS red, r.alcance,
       x.estado AS estado_participacion,
       x.fecha_inicio_participacion, x.fecha_fin_participacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN red_investigacion r ON r.id_actividad = x.id_actividad
JOIN actividad_certificable a ON a.id_actividad = r.id_actividad
WHERE p.cedula = 'SIM-V2-001'
ORDER BY a.nombre;

-- BLOQUE D. INDICADORES Y CONSULTAS CRUZADAS (4 consultas)

-- D26. Produccion/actividad registrada por departamento y categoria.
-- Cuenta actividades distintas con algun participante del departamento,
-- no todas las actividades producidas oficialmente por ese departamento.
SELECT p.departamento, a.categoria,
       COUNT(DISTINCT x.id_actividad) AS actividades_distintas
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
WHERE p.departamento IS NOT NULL
GROUP BY p.departamento, a.categoria
ORDER BY p.departamento, a.categoria;

-- D27. Proyectos relacionados con publicaciones; no confundir con autores.
SELECT pr.codigo, pr.nombre,
       COUNT(DISTINCT CASE WHEN a.categoria = 'PUBLICACION'
                           THEN a.id_actividad END) AS publicaciones_vinculadas
FROM proyecto_investigacion pr
LEFT JOIN actividad_proyecto ap ON ap.id_proyecto = pr.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = ap.id_actividad
GROUP BY pr.id_proyecto, pr.codigo, pr.nombre
ORDER BY publicaciones_vinculadas DESC, pr.codigo;

-- D28. Personas con mayor diversidad de categorias de participacion.
SELECT p.cedula, p.nombres || ' ' || p.apellidos AS persona,
       COUNT(DISTINCT CASE WHEN x.id_proyecto IS NOT NULL
                           THEN 'PROYECTO' ELSE a.categoria END) AS categorias_distintas,
       COUNT(x.id_participacion) AS participaciones
FROM persona p
LEFT JOIN participacion x ON x.id_persona = p.id_persona
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
GROUP BY p.id_persona, p.cedula, p.nombres, p.apellidos
ORDER BY categorias_distintas DESC, participaciones DESC, p.cedula;

-- D29. Registros bibliograficos incompletos como diagnostico de calidad.
-- ISBN/DOI nulos NO significan automaticamente que deba denegarse certificado.
SELECT 'LIBRO' AS categoria, a.nombre, 'SIN ISBN' AS dato_ausente
FROM libro l
JOIN actividad_certificable a ON a.id_actividad = l.id_actividad
WHERE l.isbn IS NULL
UNION ALL
SELECT 'PUBLICACION' AS categoria, a.nombre, 'SIN DOI' AS dato_ausente
FROM publicacion u
JOIN actividad_certificable a ON a.id_actividad = u.id_actividad
WHERE u.doi IS NULL
ORDER BY categoria, nombre;

-- BLOQUE E. PREPARACION PARA SIMULAR CERTIFICADOS (4 consultas)

-- E30. Bandeja de actividades seleccionables del docente.
-- SIN_SOLICITUD no equivale a ELEGIBLE. Las reglas institucionales siguen
-- pendientes; solo mostramos hechos registrados y si existe una solicitud.
SELECT x.id_participacion,
       CASE WHEN x.id_proyecto IS NOT NULL THEN 'PROYECTO'
            ELSE a.categoria END AS categoria,
       COALESCE(pr.nombre, a.nombre) AS actividad,
       x.estado AS estado_participacion,
       pr.estado AS estado_proyecto,
       CASE WHEN s.id_solicitud IS NULL THEN 'SIN SOLICITUD'
            ELSE s.estado END AS situacion_solicitud
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
LEFT JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
LEFT JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
LEFT JOIN solicitud_certificado s
       ON s.id_persona = x.id_persona
      AND s.id_participacion = x.id_participacion
WHERE p.cedula = 'SIM-V2-001'
ORDER BY categoria, actividad;

-- E31. Datos de UNA participacion concreta elegida por el docente.
-- Ejemplo: Carlos solicita informacion del libro Fundamentos de IA.
-- Este SELECT no crea la solicitud ni autoriza la emision.
SELECT p.id_persona, p.cedula,
       p.nombres || ' ' || p.apellidos AS solicitante,
       x.id_participacion, a.id_actividad, a.categoria, a.nombre AS actividad,
       x.estado AS estado_participacion, l.isbn, l.fecha_publicacion,
       (SELECT LISTAGG(f.funcion, ', ') WITHIN GROUP (ORDER BY f.funcion)
        FROM participacion_funcion f
        WHERE f.id_participacion = x.id_participacion) AS funciones
FROM persona p
JOIN participacion x ON x.id_persona = p.id_persona
JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
JOIN libro l ON l.id_actividad = a.id_actividad
WHERE p.cedula = 'SIM-V2-001'
  AND a.nombre = 'Fundamentos de inteligencia artificial [DEMO]';

-- E32. Director firmante habilitado y su imagen: solo metadatos, no BLOB.
-- El mecanismo de PDF recuperara firma_imagen con control de permisos.
SELECT d.id_director_firmante,
       p.nombres || ' ' || p.apellidos AS firmante,
       d.cargo, d.estado, d.tipo_archivo,
       d.fecha_inicio_vigencia, d.fecha_fin_vigencia,
       DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM director_firmante d
JOIN persona p ON p.id_persona = d.id_persona
WHERE d.estado = 'ACTIVO'
  AND d.fecha_inicio_vigencia <= SYSDATE
  AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia);

-- E33. Historial de firmantes (incluye versiones de una misma persona).
SELECT d.id_director_firmante,
       p.nombres || ' ' || p.apellidos AS firmante,
       d.cargo, d.estado,
       d.fecha_inicio_vigencia, d.fecha_fin_vigencia,
       d.tipo_archivo, DBMS_LOB.GETLENGTH(d.firma_imagen) AS bytes_firma
FROM director_firmante d
JOIN persona p ON p.id_persona = d.id_persona
ORDER BY d.fecha_inicio_vigencia, d.id_director_firmante;

-- FIN. 33 CONSULTAS, TODAS SOLO LECTURA.
-- SIGUIENTE ETAPA: registrar casos/solicitudes/revisiones y emitir certificados
-- mediante transacciones controladas, luego preparar consultas de seguimiento.

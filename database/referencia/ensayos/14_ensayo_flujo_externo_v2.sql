-- TESIS ESPE · 14 · ENSAYO DEL FLUJO EXTERNO V2
-- ATENCION: INSERTA/ACTUALIZA DATOS Y HACE COMMIT.
-- Requiere que las 6 consultas del script 13 hayan sido correctas.
-- En DBeaver seleccionar TODO EL BLOQUE desde DECLARE hasta END;
-- y ejecutar mediante Ctrl+Enter. NO seleccionar la barra / final.
-- EJECUTAR SOLO UNA VEZ. No tener otras transacciones pendientes.
-- Esta simulacion usa datos ficticios, sin PDF ni autenticacion/correo reales.
-- Resultados: 1 caso, 3 solicitudes, 3 revisiones, 1 certificado;
-- 1 EMITIDA, 1 OBSERVADA y 1 DENEGADA.
-- La denegacion y observacion son decisiones ficticias del analista:
-- NO representan reglas oficiales ni la politica general de certificacion.

DECLARE
    v_persona           persona.id_persona%TYPE;
    v_analista          persona.id_persona%TYPE;
    v_asignador         persona.id_persona%TYPE;
    v_firmante          director_firmante.id_director_firmante%TYPE;
    v_part_p01          participacion.id_participacion%TYPE;
    v_part_p03          participacion.id_participacion%TYPE;
    v_part_libro        participacion.id_participacion%TYPE;
    v_id_caso           caso_administrativo.id_caso%TYPE;
    v_sol_emitir        solicitud_certificado.id_solicitud%TYPE;
    v_sol_observar      solicitud_certificado.id_solicitud%TYPE;
    v_sol_denegar       solicitud_certificado.id_solicitud%TYPE;
    v_certificado       certificado.id_certificado%TYPE;
    v_identificador     certificado.identificador%TYPE;
    v_cuenta            NUMBER;
    v_recepcion         TIMESTAMP := LOCALTIMESTAMP - INTERVAL '3' DAY;
    v_asignacion        TIMESTAMP := LOCALTIMESTAMP - INTERVAL '2' DAY;
    v_inicio_atencion   TIMESTAMP := LOCALTIMESTAMP - INTERVAL '1' DAY;
    v_asunto            VARCHAR2(255) := 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES';
BEGIN
    SAVEPOINT ensayo_externo_v2;

    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'TESIS_ESPE'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'TESIS_ESPE' THEN
        RAISE_APPLICATION_ERROR(-20300,'Conectarse al esquema TESIS_ESPE.');
    END IF;

    -- A. Verificacion de identidad, responsabilidades y firmante.
    SELECT id_persona INTO v_persona FROM persona
     WHERE cedula = 'SIM-V2-002';

    SELECT p.id_persona INTO v_analista
      FROM persona p
      JOIN persona_rol pr ON pr.id_persona = p.id_persona
      JOIN rol r ON r.id_rol = pr.id_rol
     WHERE p.cedula = 'SIM-V2-012' AND r.nombre = 'ANALISTA';

    SELECT p.id_persona INTO v_asignador
      FROM persona p
      JOIN persona_rol pr ON pr.id_persona = p.id_persona
      JOIN rol r ON r.id_rol = pr.id_rol
     WHERE p.cedula = 'SIM-V2-015'
       AND r.nombre = 'DIRECTOR_INVESTIGACION';

    SELECT d.id_director_firmante INTO v_firmante
      FROM director_firmante d
     WHERE d.id_persona = v_asignador
       AND d.estado = 'ACTIVO'
       AND d.fecha_inicio_vigencia <= SYSDATE
       AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
       AND d.tipo_archivo IN ('image/png','image/jpeg')
       AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;

    -- B. Seleccion de tres participaciones distintas de Lucia.
    SELECT x.id_participacion INTO v_part_p01
      FROM participacion x
      JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
     WHERE x.id_persona = v_persona AND pr.codigo = 'SIM-V2-P01'
       AND x.estado = 'COMPLETADA' AND pr.estado = 'LIQUIDADO';

    SELECT x.id_participacion INTO v_part_p03
      FROM participacion x
      JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
     WHERE x.id_persona = v_persona AND pr.codigo = 'SIM-V2-P03'
       AND x.estado = 'COMPLETADA' AND pr.estado = 'EN_CIERRE';

    SELECT x.id_participacion INTO v_part_libro
      FROM participacion x
      JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
      JOIN libro li ON li.id_actividad = a.id_actividad
     WHERE x.id_persona = v_persona AND li.isbn = 'SIM-ISBN-002'
       AND a.categoria = 'LIBRO' AND x.estado = 'COMPLETADA';

    IF v_part_p01 = v_part_p03 OR v_part_p01 = v_part_libro
       OR v_part_p03 = v_part_libro THEN
       RAISE_APPLICATION_ERROR(-20301,'Las participaciones no son distintas.');
    END IF;

    SELECT COUNT(*) INTO v_cuenta
      FROM solicitud_certificado
     WHERE id_persona = v_persona
       AND id_participacion IN (v_part_p01, v_part_p03, v_part_libro);
    IF v_cuenta <> 0 THEN
        RAISE_APPLICATION_ERROR(-20302,
            'Una de las participaciones ya tiene solicitud. No repetir el ensayo.');
    END IF;

    SELECT COUNT(*) INTO v_cuenta
      FROM caso_administrativo
     WHERE id_persona_solicitante = v_persona AND asunto = v_asunto;
    IF v_cuenta <> 0 THEN
        RAISE_APPLICATION_ERROR(-20303,'Este caso externo ya fue creado.');
    END IF;

    -- C. Recepcion del correo y registro del caso (correo simulado).
    INSERT INTO caso_administrativo
       (id_persona_solicitante, fecha_recepcion, estado, asunto, observacion)
    VALUES
       (v_persona, v_recepcion, 'RECIBIDO', v_asunto,
        'SIMULACION V2: correo de antiguo docente; no se consultan credenciales Mi ESPE')
    RETURNING id_caso INTO v_id_caso;

    -- D. Director asigna el caso a Paula. No es una segunda aprobacion.
    UPDATE caso_administrativo
       SET id_analista = v_analista,
           id_asignador = v_asignador,
           fecha_asignacion = v_asignacion,
           estado = 'ASIGNADO'
     WHERE id_caso = v_id_caso AND estado = 'RECIBIDO';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20304,'Fallo al asignar el caso.');
    END IF;

    -- E. Tres solicitudes individuales pertenecen al MISMO caso y persona.
    INSERT INTO solicitud_certificado
       (id_persona,id_participacion,id_caso,fecha_solicitud,estado,observacion)
    VALUES (v_persona,v_part_p01,v_id_caso,v_recepcion,'REGISTRADA',
            'ENSAYO EXTERNO V2 - Proyecto P01 - se evaluara para EMITIR')
    RETURNING id_solicitud INTO v_sol_emitir;

    INSERT INTO solicitud_certificado
       (id_persona,id_participacion,id_caso,fecha_solicitud,estado,observacion)
    VALUES (v_persona,v_part_libro,v_id_caso,v_recepcion,'REGISTRADA',
            'ENSAYO EXTERNO V2 - Libro SIM-ISBN-002 - se evaluara para OBSERVAR')
    RETURNING id_solicitud INTO v_sol_observar;

    INSERT INTO solicitud_certificado
       (id_persona,id_participacion,id_caso,fecha_solicitud,estado,observacion)
    VALUES (v_persona,v_part_p03,v_id_caso,v_recepcion,'REGISTRADA',
            'ENSAYO EXTERNO V2 - Proyecto P03 - se evaluara para NO_EMITIR')
    RETURNING id_solicitud INTO v_sol_denegar;

    -- F. Analista inicia atencion.
    UPDATE caso_administrativo
       SET fecha_inicio_atencion = v_inicio_atencion,
           estado = 'EN_REVISION'
     WHERE id_caso = v_id_caso AND estado = 'ASIGNADO';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20305,'Fallo al iniciar la atencion.');
    END IF;

    UPDATE solicitud_certificado
       SET estado = 'EN_REVISION'
     WHERE id_caso = v_id_caso AND estado = 'REGISTRADA';
    IF SQL%ROWCOUNT <> 3 THEN
        RAISE_APPLICATION_ERROR(-20306,'No se iniciaron las tres revisiones.');
    END IF;

    -- G. Solicitud 1: RESOLUCION=EMITIR, ESTADO final=EMITIDA.
    INSERT INTO revision_administrativa
       (id_solicitud,id_analista,fecha_revision,resolucion,motivo)
    VALUES (v_sol_emitir,v_analista,LOCALTIMESTAMP,'EMITIR',
       'ENSAYO V2: proyecto P01 liquidado y participacion completada. Regla del escenario.');

    UPDATE solicitud_certificado SET estado = 'APROBADA'
     WHERE id_solicitud = v_sol_emitir AND estado = 'EN_REVISION';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20307,'No se pudo aprobar solicitud 1.');
    END IF;

    v_identificador := 'DEMO-EXT-C' || TO_CHAR(v_id_caso) || '-S' || TO_CHAR(v_sol_emitir);
    INSERT INTO certificado
       (id_solicitud,id_director_firmante,identificador,fecha_emision)
    VALUES (v_sol_emitir,v_firmante,v_identificador,LOCALTIMESTAMP)
    RETURNING id_certificado INTO v_certificado;

    UPDATE solicitud_certificado SET estado = 'EMITIDA'
     WHERE id_solicitud = v_sol_emitir AND estado = 'APROBADA';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20308,'No se pudo marcar solicitud 1 como emitida.');
    END IF;

    -- H. Solicitud 2: RESOLUCION=OBSERVAR, ESTADO final=OBSERVADA.
    -- Se simula una aclaracion administrativa del texto que ira al PDF,
    -- sin desconfiar ni modificar la participacion institucional.
    INSERT INTO revision_administrativa
       (id_solicitud,id_analista,fecha_revision,resolucion,motivo)
    VALUES (v_sol_observar,v_analista,LOCALTIMESTAMP,'OBSERVAR',
       'ENSAYO V2: pendiente aclarar el texto descriptivo solicitado para el certificado del libro.');

    UPDATE solicitud_certificado SET estado = 'OBSERVADA'
     WHERE id_solicitud = v_sol_observar AND estado = 'EN_REVISION';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20309,'No se pudo observar solicitud 2.');
    END IF;

    -- I. Solicitud 3: RESOLUCION=NO_EMITIR, ESTADO final=DENEGADA.
    -- Decisión de PRUEBA; estar EN_CIERRE NO implica automaticamente
    -- la denegacion institucional de cualquier certificado.
    INSERT INTO revision_administrativa
       (id_solicitud,id_analista,fecha_revision,resolucion,motivo)
    VALUES (v_sol_denegar,v_analista,LOCALTIMESTAMP,'NO_EMITIR',
       'ENSAYO V2: denegacion simulada de proyecto EN_CIERRE; criterio provisional no ratificado por ESPE.');

    UPDATE solicitud_certificado SET estado = 'DENEGADA'
     WHERE id_solicitud = v_sol_denegar AND estado = 'EN_REVISION';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20310,'No se pudo denegar solicitud 3.');
    END IF;

    -- J. Caso permanece EN_REVISION: la solicitud observada aun esta pendiente.
    -- No asignamos FECHA_CIERRE hasta resolver la observacion.
    SELECT COUNT(*) INTO v_cuenta
      FROM solicitud_certificado
     WHERE id_caso = v_id_caso AND estado = 'OBSERVADA';
    IF v_cuenta <> 1 THEN
        RAISE_APPLICATION_ERROR(-20311,'Se esperaba una solicitud observada pendiente.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('Ensayo externo completado. Caso=' || v_id_caso);
    DBMS_OUTPUT.PUT_LINE('EMITIDA: solicitud=' || v_sol_emitir ||
                         ', certificado=' || v_certificado ||
                         ', identificador=' || v_identificador);
    DBMS_OUTPUT.PUT_LINE('OBSERVADA: solicitud=' || v_sol_observar);
    DBMS_OUTPUT.PUT_LINE('DENEGADA: solicitud=' || v_sol_denegar);
    DBMS_OUTPUT.PUT_LINE('Caso queda EN_REVISION, sin fecha de cierre.');
EXCEPTION
    WHEN NO_DATA_FOUND THEN
        ROLLBACK TO ensayo_externo_v2;
        RAISE_APPLICATION_ERROR(-20312,
          'No existe persona, rol, participacion o firma prevista. Ejecuta las consultas 13.');
    WHEN TOO_MANY_ROWS THEN
        ROLLBACK TO ensayo_externo_v2;
        RAISE_APPLICATION_ERROR(-20313,
          'Se esperaba un unico actor, participacion o firmante. Revisa los duplicados.');
    WHEN OTHERS THEN
        ROLLBACK TO ensayo_externo_v2;
        RAISE;
END;
/

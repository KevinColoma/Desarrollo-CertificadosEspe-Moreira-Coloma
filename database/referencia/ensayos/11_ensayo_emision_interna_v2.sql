-- TESIS ESPE · 11 · ENSAYO CONTROLADO DE EMISION INTERNA V2
-- ATENCION: ESTE SCRIPT SI INSERTA/ACTUALIZA Y HACE COMMIT.
-- Ejecutar una sola vez en TESIS_ESPE, con ninguna otra transaccion pendiente.
-- En DBeaver seleccionar el bloque completo desde DECLARE hasta END; inclusive
-- y ejecutar con Ctrl+Enter. NO seleccionar la barra / de la ultima linea.
-- Reservado para ensayo: Carlos Andrade Demo + proyecto SIM-V2-P01.
-- Emision interna simulada: Mi ESPE no autentica usuarios en este SQL.
-- LIQUIDADO + COMPLETADA es SOLO una condicion para este caso de prueba,
-- NO una regla general de elegibilidad para libros, publicaciones, grupos o redes.
-- La generacion del PDF todavia no esta implementada; se registra su emision.

DECLARE
    v_id_persona       persona.id_persona%TYPE;
    v_id_participacion participacion.id_participacion%TYPE;
    v_id_firmante      director_firmante.id_director_firmante%TYPE;
    v_id_solicitud     solicitud_certificado.id_solicitud%TYPE;
    v_id_certificado   certificado.id_certificado%TYPE;
    v_identificador    certificado.identificador%TYPE;
    v_previas          NUMBER;
BEGIN
    SAVEPOINT ensayo_interno_v2;

    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'TESIS_ESPE'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'TESIS_ESPE' THEN
        RAISE_APPLICATION_ERROR(-20200,'Debes conectarte como TESIS_ESPE.');
    END IF;

    -- 1. Identidad y participacion seleccionada para la prueba.
    SELECT p.id_persona, x.id_participacion
      INTO v_id_persona, v_id_participacion
      FROM persona p
      JOIN participacion x ON x.id_persona = p.id_persona
      JOIN proyecto_investigacion pr ON pr.id_proyecto = x.id_proyecto
     WHERE p.cedula = 'SIM-V2-001'
       AND pr.codigo = 'SIM-V2-P01'
       AND x.estado = 'COMPLETADA'
       AND pr.estado = 'LIQUIDADO';

    -- 2. Evitar una solicitud duplicada para la misma participacion.
    SELECT COUNT(*) INTO v_previas
      FROM solicitud_certificado
     WHERE id_persona = v_id_persona
       AND id_participacion = v_id_participacion;
    IF v_previas <> 0 THEN
        RAISE_APPLICATION_ERROR(-20201,
            'La participacion ya tiene solicitud. No repetir el ensayo.');
    END IF;

    -- 3. Identificar una version vigente de la firma visual.
    SELECT d.id_director_firmante INTO v_id_firmante
      FROM director_firmante d
     WHERE d.estado = 'ACTIVO'
       AND d.fecha_inicio_vigencia <= SYSDATE
       AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
       AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;

    -- 4. Crear solicitud interna, sin caso administrativo.
    INSERT INTO solicitud_certificado
        (id_persona, id_participacion, id_caso,
         fecha_solicitud, estado, observacion)
    VALUES
        (v_id_persona, v_id_participacion, NULL,
         LOCALTIMESTAMP, 'REGISTRADA',
         'ENSAYO INTERNO V2 - DATOS FICTICIOS; ingreso Mi ESPE simulado')
    RETURNING id_solicitud INTO v_id_solicitud;

    -- 5. Simular evaluacion automatica del escenario (sin analista).
    UPDATE solicitud_certificado
       SET estado = 'APROBADA'
     WHERE id_solicitud = v_id_solicitud AND estado = 'REGISTRADA';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20202,'No fue posible aprobar la solicitud.');
    END IF;

    -- 6. Registrar certificado con la version del firmante seleccionado.
    v_identificador := 'DEMO-INT-' || TO_CHAR(v_id_solicitud);
    INSERT INTO certificado
        (id_solicitud, id_director_firmante, identificador, fecha_emision)
    VALUES
        (v_id_solicitud, v_id_firmante, v_identificador, LOCALTIMESTAMP)
    RETURNING id_certificado INTO v_id_certificado;

    -- 7. Marcar la solicitud como emitida en la MISMA transaccion.
    UPDATE solicitud_certificado
       SET estado = 'EMITIDA'
     WHERE id_solicitud = v_id_solicitud AND estado = 'APROBADA';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20203,'No fue posible cerrar la emision.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('Ensayo exitoso. Solicitud=' || v_id_solicitud ||
                         '; Certificado=' || v_id_certificado ||
                         '; Identificador=' || v_identificador ||
                         '; Firmante=' || v_id_firmante);
EXCEPTION
    WHEN NO_DATA_FOUND THEN
        ROLLBACK TO ensayo_interno_v2;
        RAISE_APPLICATION_ERROR(-20204,
            'Falta participacion con estados previstos o firmante vigente. Ejecuta el script 10.');
    WHEN OTHERS THEN
        ROLLBACK TO ensayo_interno_v2;
        RAISE;
END;
/

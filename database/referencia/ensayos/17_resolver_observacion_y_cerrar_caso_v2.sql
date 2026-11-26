-- TESIS ESPE · 17 · RESOLVER SOLICITUD OBSERVADA Y CERRAR CASO
-- ATENCION: MODIFICA DATOS y HACE COMMIT. Ejecutar SOLO UNA VEZ.
-- Requiere ensayos 11 y 14 y verificaciones correctas del script 16.
-- En DBeaver seleccionar TODO desde DECLARE hasta END; (sin la barra /)
-- y ejecutar como UNA SENTENCIA con Ctrl+Enter.
-- No tener otras transacciones sin confirmar en esta conexion.
-- SIMULACION: la aclaracion del libro se presume recibida en esta prueba.
-- No representa una decision ni politica institucional definitiva.

DECLARE
    v_caso         caso_administrativo.id_caso%TYPE;
    v_persona      persona.id_persona%TYPE;
    v_analista     persona.id_persona%TYPE;
    v_solicitud    solicitud_certificado.id_solicitud%TYPE;
    v_firmante     director_firmante.id_director_firmante%TYPE;
    v_certificado  certificado.id_certificado%TYPE;
    v_codigo       certificado.identificador%TYPE;
    v_n            NUMBER;
BEGIN
    SAVEPOINT resolver_observacion_v2;

    IF SYS_CONTEXT('USERENV','SESSION_USER') <> 'TESIS_ESPE'
       OR SYS_CONTEXT('USERENV','CURRENT_SCHEMA') <> 'TESIS_ESPE' THEN
        RAISE_APPLICATION_ERROR(-20400, 'Conectarse como TESIS_ESPE.');
    END IF;

    -- 1. Localizar el caso exacto de Lucia y comprobar su estado.
    SELECT c.id_caso, c.id_persona_solicitante, c.id_analista
      INTO v_caso, v_persona, v_analista
      FROM caso_administrativo c
      JOIN persona p ON p.id_persona = c.id_persona_solicitante
     WHERE p.cedula = 'SIM-V2-002'
       AND c.asunto = 'ENSAYO EXTERNO V2 - LUCIA - TRES SOLICITUDES'
       AND c.estado = 'EN_REVISION'
       AND c.fecha_cierre IS NULL;

    -- 2. Verificar que el analista asignado mantiene ese rol.
    SELECT COUNT(*) INTO v_n
      FROM persona_rol pr JOIN rol r ON r.id_rol = pr.id_rol
     WHERE pr.id_persona = v_analista AND r.nombre = 'ANALISTA';
    IF v_n <> 1 THEN
        RAISE_APPLICATION_ERROR(-20401,'Analista asignado sin rol ANALISTA.');
    END IF;

    -- 3. Confirmar que el caso tiene EXACTAMENTE tres solicitudes:
    --    una emitida, otra observada y otra denegada.
    SELECT COUNT(*) INTO v_n
      FROM solicitud_certificado
     WHERE id_caso = v_caso AND id_persona = v_persona;
    IF v_n <> 3 THEN
        RAISE_APPLICATION_ERROR(-20402,'El caso no contiene exactamente tres solicitudes.');
    END IF;

    SELECT COUNT(*) INTO v_n
      FROM solicitud_certificado
     WHERE id_caso = v_caso AND estado IN ('EMITIDA','OBSERVADA','DENEGADA');
    IF v_n <> 3 THEN
        RAISE_APPLICATION_ERROR(-20403,'Los estados previos son diferentes al ensayo 14.');
    END IF;

    SELECT COUNT(*) INTO v_n
      FROM solicitud_certificado
     WHERE id_caso = v_caso AND estado = 'EMITIDA';
    IF v_n <> 1 THEN
        RAISE_APPLICATION_ERROR(-20404,'Se esperaba una solicitud emitida.');
    END IF;

    SELECT COUNT(*) INTO v_n
      FROM solicitud_certificado
     WHERE id_caso = v_caso AND estado = 'DENEGADA';
    IF v_n <> 1 THEN
        RAISE_APPLICATION_ERROR(-20405,'Se esperaba una solicitud denegada.');
    END IF;

    -- 4. Ubicar la solicitud observada del libro SIM-ISBN-002.
    SELECT s.id_solicitud INTO v_solicitud
      FROM solicitud_certificado s
      JOIN participacion x ON x.id_participacion = s.id_participacion
      JOIN actividad_certificable a ON a.id_actividad = x.id_actividad
      JOIN libro li ON li.id_actividad = a.id_actividad
     WHERE s.id_caso = v_caso
       AND s.id_persona = v_persona
       AND s.estado = 'OBSERVADA'
       AND a.categoria = 'LIBRO'
       AND li.isbn = 'SIM-ISBN-002';

    -- Debe existir exactamente una revision anterior OBSERVAR.
    SELECT COUNT(*) INTO v_n
      FROM revision_administrativa
     WHERE id_solicitud = v_solicitud AND resolucion = 'OBSERVAR';
    IF v_n <> 1 THEN
        RAISE_APPLICATION_ERROR(-20406,'No hay una unica observacion previa.');
    END IF;

    SELECT COUNT(*) INTO v_n
      FROM certificado WHERE id_solicitud = v_solicitud;
    IF v_n <> 0 THEN
        RAISE_APPLICATION_ERROR(-20407,'La solicitud observada ya tiene certificado.');
    END IF;

    -- 5. Seleccionar unicamente el firmante activo y vigente.
    SELECT d.id_director_firmante INTO v_firmante
      FROM director_firmante d
     WHERE d.estado = 'ACTIVO'
       AND d.fecha_inicio_vigencia <= SYSDATE
       AND (d.fecha_fin_vigencia IS NULL OR SYSDATE < d.fecha_fin_vigencia)
       AND d.tipo_archivo IN ('image/png','image/jpeg')
       AND DBMS_LOB.GETLENGTH(d.firma_imagen) > 0;

    -- 6. La docente simula haber respondido la observacion.
    --    El comentario original permanece en revision_administrativa.
    UPDATE solicitud_certificado
       SET estado = 'EN_REVISION',
           observacion = 'ENSAYO V2: se recibio aclaracion del texto descriptivo del libro; analista reevaluo la misma solicitud.'
     WHERE id_solicitud = v_solicitud AND estado = 'OBSERVADA';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20408,'No fue posible reabrir la solicitud observada.');
    END IF;

    -- 7. Registrar segunda revision: historial OBSERVAR -> EMITIR.
    INSERT INTO revision_administrativa
       (id_solicitud,id_analista,fecha_revision,resolucion,motivo)
    VALUES
       (v_solicitud,v_analista,LOCALTIMESTAMP,'EMITIR',
        'ENSAYO V2: aclaracion descriptiva recibida; se autoriza emision del certificado del libro.');

    UPDATE solicitud_certificado
       SET estado = 'APROBADA'
     WHERE id_solicitud = v_solicitud AND estado = 'EN_REVISION';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20409,'No fue posible aprobar la solicitud del libro.');
    END IF;

    -- 8. Emitir el certificado, usando la version vigente de la firma.
    v_codigo := 'DEMO-EXT-C' || TO_CHAR(v_caso) || '-S' || TO_CHAR(v_solicitud);
    INSERT INTO certificado
       (id_solicitud,id_director_firmante,identificador,fecha_emision)
    VALUES (v_solicitud,v_firmante,v_codigo,LOCALTIMESTAMP)
    RETURNING id_certificado INTO v_certificado;

    UPDATE solicitud_certificado
       SET estado = 'EMITIDA'
     WHERE id_solicitud = v_solicitud AND estado = 'APROBADA';
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20410,'No fue posible finalizar la emision del libro.');
    END IF;

    -- 9. Solo se puede cerrar cuando TODAS las solicitudes son terminales.
    SELECT COUNT(*) INTO v_n
      FROM solicitud_certificado
     WHERE id_caso = v_caso
       AND estado NOT IN ('EMITIDA','DENEGADA','CERRADA_SIN_EMISION');
    IF v_n <> 0 THEN
        RAISE_APPLICATION_ERROR(-20411,'El caso mantiene solicitudes pendientes.');
    END IF;

    UPDATE caso_administrativo
       SET estado = 'CERRADO',
           fecha_cierre = LOCALTIMESTAMP,
           observacion = SUBSTR(
             NVL(observacion,'') || CHR(10) ||
             'ENSAYO V2: caso cerrado despues de resolver la observacion del libro.', 1, 1000)
     WHERE id_caso = v_caso
       AND estado = 'EN_REVISION' AND fecha_cierre IS NULL;
    IF SQL%ROWCOUNT <> 1 THEN
        RAISE_APPLICATION_ERROR(-20412,'No fue posible cerrar el caso.');
    END IF;

    COMMIT;
    DBMS_OUTPUT.PUT_LINE('Caso CERRADO: ' || v_caso);
    DBMS_OUTPUT.PUT_LINE('Solicitud del libro EMITIDA: ' || v_solicitud);
    DBMS_OUTPUT.PUT_LINE('Certificado: ' || v_certificado || ' (' || v_codigo || ')');
    DBMS_OUTPUT.PUT_LINE('La solicitud conserva dos revisiones: OBSERVAR y EMITIR.');
EXCEPTION
    WHEN NO_DATA_FOUND THEN
        ROLLBACK TO resolver_observacion_v2;
        RAISE_APPLICATION_ERROR(-20413,
            'Falta caso, solicitud o firmante esperado. Ejecuta el script 16.');
    WHEN TOO_MANY_ROWS THEN
        ROLLBACK TO resolver_observacion_v2;
        RAISE_APPLICATION_ERROR(-20414,
            'Se esperaba un solo caso, solicitud o firmante. Revisa duplicados.');
    WHEN OTHERS THEN
        ROLLBACK TO resolver_observacion_v2;
        RAISE;
END;
/

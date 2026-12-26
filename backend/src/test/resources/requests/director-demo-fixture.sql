-- Archivo: director-demo-fixture.sql. Modulo: certificados.
-- Solo H2: auditoria de confirmacion simulada y ocho proyectos en cinco departamentos.
-- Conserva los proyectos 8801/8802 y todas sus relaciones; no crea participaciones ni historicos.
CREATE TABLE IF NOT EXISTS SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION (
    id_solicitud BIGINT PRIMARY KEY REFERENCES SIGI4C_OWNER.SOLICITUD_CERTIFICADO,
    id_revision BIGINT NOT NULL UNIQUE REFERENCES SIGI4C_OWNER.REVISION_ADMINISTRATIVA,
    actor_id BIGINT NOT NULL REFERENCES SIGI4C_OWNER.PERSONA,
    confirmed_at TIMESTAMP(6) NOT NULL,
    id_certificado BIGINT NOT NULL UNIQUE REFERENCES SIGI4C_OWNER.CERTIFICADO
);
CREATE TABLE SIGI4C_OWNER.DEMO_PROJECT_DEPARTMENT (
    id_proyecto BIGINT PRIMARY KEY REFERENCES SIGI4C_OWNER.PROYECTO_INVESTIGACION,
    department VARCHAR(150) NOT NULL
);
INSERT INTO SIGI4C_OWNER.DEMO_PROJECT_DEPARTMENT VALUES
    (8801,'Computación'),
    (8802,'Mecánica');

-- Seis proyectos exclusivos del dashboard; sin vinculos con actividades o certificados.
INSERT INTO SIGI4C_OWNER.PROYECTO_INVESTIGACION
    (id_proyecto, codigo, nombre, estado, fecha_inicio, fecha_fin, fecha_liquidacion, observacion_estado) VALUES
    (8811,'SYNTHETIC-DASH-02','Analítica de aprendizaje · Demo','EN_EJECUCION',
     DATE '2025-09-01',DATE '2026-11-30',NULL,'Resultados en cierre; sin liquidacion'),
    (8812,'SYNTHETIC-DASH-03','Observatorio de biodiversidad · Demo','LIQUIDADO',
     DATE '2025-02-01',DATE '2026-06-30',DATE '2026-08-15','Liquidacion sintetica registrada'),
    (8813,'SYNTHETIC-DASH-04','Microred de energía renovable · Demo','EN_EJECUCION',
     DATE '2026-04-01',NULL,NULL,'Proyecto ficticio para el dashboard'),
    (8814,'SYNTHETIC-DASH-05','Eficiencia térmica experimental · Demo','CERRADO',
     DATE '2025-04-01',DATE '2026-09-30',NULL,'Cierre sintetico; sin liquidacion'),
    (8815,'SYNTHETIC-DASH-06','Materiales para prototipado · Demo','EN_EJECUCION',
     DATE '2026-05-01',NULL,NULL,'Proyecto ficticio para el dashboard'),
    (8817,'SYNTHETIC-DASH-08','Cartografía de riesgos · Demo','LIQUIDADO',
     DATE '2025-01-01',DATE '2026-09-15',DATE '2026-10-01','Liquidacion sintetica registrada');
INSERT INTO SIGI4C_OWNER.DEMO_PROJECT_DEPARTMENT VALUES
    (8811,'Computación'),
    (8812,'Exactas'),
    (8813,'Eléctrica'),
    (8814,'Eléctrica'),
    (8815,'Mecánica'),
    (8817,'Seguridad');

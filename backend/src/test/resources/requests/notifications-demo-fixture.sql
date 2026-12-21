-- Archivo: notifications-demo-fixture.sql. Modulo: certificados.
-- Solo H2 synthetic-pdf: una marca de lectura por actor y firma, sin modificar historicos.
CREATE TABLE SIGI4C_OWNER.DEMO_NOTIFICATION_READ (
    actor_id BIGINT NOT NULL REFERENCES SIGI4C_OWNER.PERSONA,
    id_solicitud BIGINT NOT NULL REFERENCES SIGI4C_OWNER.DEMO_SIGNATURE_CONFIRMATION(id_solicitud),
    PRIMARY KEY (actor_id,id_solicitud)
);

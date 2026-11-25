-- Archivo: V2__seed_certificate.sql.
-- Modulo: certificados.
-- Que hace: inserta un registro inicial de prueba.
-- Descripcion: permite validar la lectura de datos desde la plantilla base.

INSERT INTO CERTIFICADOS.CERTIFICATE (
    ID_CERTIFICATE,
    CODE,
    NAME,
    DESCRIPTION,
    STATUS,
    CREATED_BY,
    CREATED_AT,
    RECORD_STATUS
) VALUES (
    CERTIFICADOS.SEQ_CERTIFICATE.NEXTVAL,
    'CERT-DEMO-001',
    'Certificado de ejemplo',
    'Registro inicial para validar la conexion con Oracle.',
    'ACTIVE',
    'system',
    SYSTIMESTAMP,
    'A'
);

COMMIT;

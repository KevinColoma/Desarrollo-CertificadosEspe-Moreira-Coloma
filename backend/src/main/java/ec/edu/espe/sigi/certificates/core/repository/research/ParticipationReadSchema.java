package ec.edu.espe.sigi.certificates.core.repository.research;

/** Catalogo cerrado de objetos SQL. No selecciona conexiones ni acepta nombres desde HTTP/configuracion. */
public enum ParticipationReadSchema {
    HISTORICAL,
    SIGI4C;

    String qualify(String historicalSql) {
        return this == HISTORICAL ? historicalSql : historicalSql.replace("TESIS_ESPE.", "SIGI4C_OWNER.");
    }
}

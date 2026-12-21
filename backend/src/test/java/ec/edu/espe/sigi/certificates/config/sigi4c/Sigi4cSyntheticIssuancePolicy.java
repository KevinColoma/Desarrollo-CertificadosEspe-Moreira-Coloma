/**
 * Archivo: Sigi4cSyntheticIssuancePolicy.java. Modulo: certificados.
 * Selector de escenarios H2, no politica de elegibilidad institucional.
 * 8104 demuestra emision; 8105 y los demas conservan solo el seguimiento.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

final class Sigi4cSyntheticIssuancePolicy {
    boolean shouldDemonstrateIssuance(long participationId) {
        return participationId == 8104;
    }
}

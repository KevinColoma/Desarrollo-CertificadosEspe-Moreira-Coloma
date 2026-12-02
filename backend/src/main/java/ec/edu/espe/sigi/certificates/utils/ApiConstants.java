/**
 * Archivo: ApiConstants.java.
 * Modulo: certificados.
 * Que hace: centraliza las constantes de rutas de la API.
 * Descripcion: evita repetir prefijos y versiones en los controladores.
 */
package ec.edu.espe.sigi.certificates.utils;


public final class ApiConstants {

    public static final String API_V1 = "/api/v1.0";
    public static final String PRIVATE = "/private";
    public static final String PUBLIC = "/public";
    public static final String OWN_PARTICIPATIONS = API_V1 + PRIVATE + "/me/participations";
    public static final String PARTICIPATION_DETAIL = "/{participationId}";
    public static final String OWN_CERTIFICATE_REQUESTS = API_V1 + PRIVATE + "/me/certificate-requests";
    public static final String CERTIFICATE_REQUEST_DETAIL = "/{requestId}";

    private ApiConstants() {
    }
}

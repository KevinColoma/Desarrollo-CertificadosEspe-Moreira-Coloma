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

    private ApiConstants() {
    }
}

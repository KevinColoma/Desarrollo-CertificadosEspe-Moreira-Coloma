/**
 * Archivo: MockPermissionExtension.java. Modulo: certificados.
 * Puerto opt-in del host mock; por defecto no agrega capacidades.
 * La implementacion H2 vive solo en pruebas, sin autorizar rutas por su presencia.
 */
package ec.edu.espe.sigi.certificates.security;

import java.util.List;

@FunctionalInterface
public interface MockPermissionExtension {
    MockPermissionExtension NONE = actor -> List.of();

    List<String> permissionsFor(MockPrincipal actor);
}

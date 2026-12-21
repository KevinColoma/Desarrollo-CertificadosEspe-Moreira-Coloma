package ec.edu.espe.sigi.certificates.config.sigi4c;

import java.util.regex.Pattern;

/**
 * Autoriza un destino por configuracion independiente, sin resolver DNS ni usar JDBC.
 * Solo admite una URL Thin TCP canonica, sin parametros ni destinos alternativos.
 */
final class Sigi4cDestinationPolicy {

    private static final String DENIED = "El destino JDBC de SIGI4C no esta autorizado.";
    private static final String LABEL = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?";
    private static final Pattern DNS_HOST = Pattern.compile(
            "(?:" + LABEL + "\\.)*[a-z](?:[a-z0-9-]{0,61}[a-z0-9])?");
    private static final Pattern PORT = Pattern.compile("[1-9][0-9]{0,4}");
    private static final Pattern IPV4_OCTET = Pattern.compile("0|[1-9][0-9]{0,2}");

    private Sigi4cDestinationPolicy() {
    }

    static String authorize(String requestedUrl, String authorizedHost,
                            String authorizedPort, String authorizedService) {
        if (!isCanonicalHost(authorizedHost)
                || authorizedPort == null || !PORT.matcher(authorizedPort).matches()
                || Integer.parseInt(authorizedPort) > 65535
                || !"sigi4c".equals(authorizedService)) {
            throw new IllegalStateException(DENIED);
        }

        // Nunca derivar la autorizacion de la URL solicitada ni normalizar entradas ambiguas.
        String authorizedUrl = "jdbc:oracle:thin:@//" + authorizedHost
                + ":" + authorizedPort + "/" + authorizedService;
        if (!authorizedUrl.equals(requestedUrl)) {
            throw new IllegalStateException(DENIED);
        }
        return authorizedUrl;
    }

    private static boolean isCanonicalHost(String host) {
        if (host == null || host.isEmpty() || host.length() > 253) {
            return false;
        }
        if (host.matches("[0-9.]+")) {
            String[] octets = host.split("\\.", -1);
            if (octets.length != 4) {
                return false;
            }
            for (String octet : octets) {
                if (!IPV4_OCTET.matcher(octet).matches() || Integer.parseInt(octet) > 255) {
                    return false;
                }
            }
            return true;
        }
        // ASCII en minusculas, sin punto final ni TLD numerico; no alias numericos de IP.
        return DNS_HOST.matcher(host).matches();
    }
}

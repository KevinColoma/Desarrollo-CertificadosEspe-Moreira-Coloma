/**
 * Archivo: ReadRequestParameters.java. Modulo: certificados.
 * Comparte las validaciones de parametros de las consultas propias.
 */
package ec.edu.espe.sigi.certificates.core.controller;

import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import org.springframework.util.MultiValueMap;

import java.util.Set;
import java.util.regex.Pattern;

public final class ReadRequestParameters {

    private static final Pattern DIGITS = Pattern.compile("[0-9]+");
    private static final long MAX_ORACLE_ID = 9_999_999_999L;

    private ReadRequestParameters() {
    }

    public static void validateParameters(MultiValueMap<String, String> parameters, Set<String> allowed) {
        parameters.forEach((name, values) -> {
            if (!allowed.contains(name) || values.size() != 1) {
                throw new BusinessException("La solicitud contiene parámetros no permitidos o repetidos.");
            }
        });
    }

    public static long oracleId(String value, String field) {
        return number(value, 1, MAX_ORACLE_ID, field);
    }

    public static int page(MultiValueMap<String, String> parameters) {
        String value = parameters.getFirst("page");
        return value == null ? 0 : (int) number(value, 0, Integer.MAX_VALUE, "page");
    }

    public static int size(MultiValueMap<String, String> parameters) {
        String value = parameters.getFirst("size");
        return value == null ? 20 : (int) number(value, 1, 100, "size");
    }

    private static long number(String value, long minimum, long maximum, String field) {
        if (value != null && DIGITS.matcher(value).matches()) {
            try {
                long parsed = Long.parseLong(value);
                if (parsed >= minimum && parsed <= maximum) {
                    return parsed;
                }
            } catch (NumberFormatException exception) {
                throw invalid(field);
            }
        }
        throw invalid(field);
    }

    public static BusinessException invalid(String field) {
        return new BusinessException("Valor inválido para " + field + ".");
    }
}

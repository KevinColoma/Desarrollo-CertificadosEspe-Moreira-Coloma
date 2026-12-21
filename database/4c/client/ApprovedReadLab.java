/**
 * Archivo: ApprovedReadLab.java. Modulo certificados.
 * Adaptador de ejecucion, no servicio: recibe configuracion por stdin privado.
 * Invoca el host existente solo en modo lectura y conserva su cierre ordenado.
 */
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ec.edu.espe.sigi.certificates.config.MockIdentityCatalog;
import ec.edu.espe.sigi.certificates.config.sigi4c.Sigi4cOperationalHttpHost;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ApprovedReadLab {
    private ApprovedReadLab() {}
    private static String text(JsonNode root, String key) {
        JsonNode value = root.get(key);
        if (value == null || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException();
        }
        return value.asText();
    }
    public static void main(String[] args) {
        try {
            if (!List.of(args).equals(List.of("--approved-readonly"))) {
                throw new IllegalArgumentException();
            }
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            String line = input.readLine();
            if (line == null || line.length() > 16384) throw new IllegalArgumentException();
            JsonNode data = new ObjectMapper().readTree(line);
            String ro = text(data, "roPassword");
            String reg = text(data, "regPassword");
            if (!ro.matches("[A-Za-z][A-Za-z0-9]{24}") || !reg.matches("[A-Za-z][A-Za-z0-9]{24}")
                    || ro.equals(reg)) throw new IllegalArgumentException();
            String readReference = text(data, "readReference");
            String httpReference = text(data, "httpReference");
            String reviewReference = text(data, "reviewReference");
            Instant expires = Instant.parse(text(data, "expiresAt"));
            if (!Instant.now().isBefore(expires)) throw new IllegalArgumentException();
            var aliases = new LinkedHashMap<String, Long>();
            for (String alias : List.of("lab-docente-a", "lab-docente-b", "lab-analista")) {
                JsonNode id = data.path("aliases").get(alias);
                if (id == null || !id.isIntegralNumber() || !id.canConvertToLong()
                        || id.asLong() <= 0 || id.asLong() > 9_999_999_999L) {
                    throw new IllegalArgumentException();
                }
                aliases.put(alias, id.asLong());
            }
            var properties = new LinkedHashMap<String, Object>(Map.of(
                    "sigi4c.jdbc-url", "jdbc:oracle:thin:@//127.0.0.1:1521/sigi4c",
                    "sigi4c.authorized-destination.host", "127.0.0.1",
                    "sigi4c.authorized-destination.port", "1521",
                    "sigi4c.authorized-destination.service", "sigi4c",
                    "app.auth.mode", "mock", "app.environment", "local",
                    "server.address", "127.0.0.1", "server.port", "18087",
                    "server.forward-headers-strategy", "none",
                    "spring.main.web-application-type", "none"));
            properties.put("sigi4c.operational.enabled", "true");
            properties.put("sigi4c.operational.read-checks-authorized", "true");
            properties.put("sigi4c.operational.authorization-reference", readReference);
            properties.put("sigi4c.operational.http.enabled", "true");
            properties.put("sigi4c.operational.jdbc.connect-millis", "3000");
            properties.put("sigi4c.operational.jdbc.outbound-millis", "5000");
            properties.put("sigi4c.operational.jdbc.login-seconds", "5");
            properties.put("sigi4c.operational.jdbc.read-millis", "10000");
            properties.put("sigi4c.ro.password", ro);
            properties.put("sigi4c.reg.password", reg);
            // No existe registration-reference: jamas activar el controlador de altas.
            var environment = new StandardEnvironment();
            environment.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
            environment.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
            environment.getPropertySources().addFirst(new MapPropertySource("approved-private-stdin", properties));
            environment.setActiveProfiles("mock");
            var approval = new Sigi4cOperationalHttpHost.Approval(
                    Sigi4cOperationalHttpHost.TransportDecision.TCP_LAB_EXPLICITLY_APPROVED,
                    httpReference, reviewReference, reviewReference, expires, "");
            // No volcar configuracion ni causas JDBC. El supervisor solo retiene marcadores cerrados.
            ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(
                    org.slf4j.Logger.ROOT_LOGGER_NAME)).setLevel(ch.qos.logback.classic.Level.WARN);
            try (var host = Sigi4cOperationalHttpHost.start(
                    environment, new MockIdentityCatalog(aliases), approval)) {
                System.out.println("SIGI4C_READY|" + host.port());
                System.out.flush();
                String command = input.readLine();
                if (command != null && !command.equals("STOP")) throw new IllegalArgumentException();
            }
            properties.clear();
            System.out.println("SIGI4C_CLOSED");
        } catch (Throwable failure) {
            // Mensajes, causas, SQL y configuracion permanecen privados.
            System.out.println("SIGI4C_FAILED");
            System.exit(1);
        }
    }
}

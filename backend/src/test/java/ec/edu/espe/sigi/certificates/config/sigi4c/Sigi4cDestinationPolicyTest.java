package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Sigi4cDestinationPolicyTest {

    private static final String URL = "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c";

    @ParameterizedTest
    @CsvSource({
            "oracle.example.invalid,15432",
            "db,1",
            "db-01.internal.invalid,65535",
            "192.0.2.10,15432"
    })
    void acceptsOnlyAnExplicitCanonicalDestination(String host, String port) {
        String url = "jdbc:oracle:thin:@//" + host + ":" + port + "/sigi4c";
        assertThat(Sigi4cDestinationPolicy.authorize(url, host, port, "sigi4c")).isEqualTo(url);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "jdbc:oracle:thin:@//other.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15433/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/other",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/XEPDB1",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/xepdb1",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/SIGI4C",
            "jdbc:oracle:thin:@//ORACLE.EXAMPLE.INVALID:15432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid.:15432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:015432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:+15432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c?oracle.net.CONNECT_TIMEOUT=1",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c;user=other",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c#fragment",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c/extra",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c/",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/other/../sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/%73igi4c",
            "jdbc:oracle:thin:@//user:synthetic@oracle.example.invalid:15432/sigi4c",
            "jdbc:oracle:thin:user/synthetic@//oracle.example.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@oracle.example.invalid:15432:sigi4c",
            "jdbc:oracle:thin:@oracle.example.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432,other.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@(DESCRIPTION=(ADDRESS=(PROTOCOL=TCP)(HOST=oracle.example.invalid)(PORT=15432))(CONNECT_DATA=(SERVICE_NAME=sigi4c)))",
            "jdbc:oracle:thin:@tcps://oracle.example.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@//[2001:db8::10]:15432/sigi4c",
            "jdbc:oracle:oci:@//oracle.example.invalid:15432/sigi4c",
            "JDBC:ORACLE:THIN:@//oracle.example.invalid:15432/sigi4c",
            " jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c ",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c\n",
            "jdbc:oracle:thin:@//oracle.example.invalid:15432/sigi4c\r\n"
    })
    void rejectsRequestedUrlsWithoutNormalizingOrInterpretingAlternativeSyntax(String requested) {
        assertDenied(requested, "oracle.example.invalid", "15432", "sigi4c");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "ORACLE.EXAMPLE.INVALID", "oracle.example.invalid.", " oracle.example.invalid",
            "oracle.example.invalid ", "oracle..invalid", "-oracle.invalid", "oracle-.invalid",
            "_oracle.invalid", "orácle.invalid", "oracle.invalid/extra", "user@oracle.invalid",
            "oracle.invalid:15432", "oracle.invalid?parameter=value",
            "[2001:db8::10]", "2001:db8::10", "127.1", "2130706433", "0x7f000001",
            "192.00.2.10", "192.0.2.256", "192.0.2.10.", "oracle.123"
    })
    void rejectsMalformedAuthorizationEvenWhenTheRequestContainsTheSameHost(String host) {
        assertDenied("jdbc:oracle:thin:@//" + host + ":15432/sigi4c", host, "15432", "sigi4c");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"0", "65536", "99999", "100000", "015432", "+15432", "-1", "15432 ", " 15432", "1e3"})
    void rejectsNonCanonicalOrOutOfRangeAuthorizedPort(String port) {
        assertDenied("jdbc:oracle:thin:@//oracle.example.invalid:" + port + "/sigi4c",
                "oracle.example.invalid", port, "sigi4c");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"XEPDB1", "xepdb1", "other", "SIGI4C", "/sigi4c", "sigi4c?parameter=value"})
    void cannotAuthorizeAnotherServiceByChangingBothConfigurationAndRequest(String service) {
        assertDenied("jdbc:oracle:thin:@//oracle.example.invalid:15432/" + service,
                "oracle.example.invalid", "15432", service);
    }

    @Test
    void rejectsOversizedDnsLabelsAndHostnames() {
        String label = "a".repeat(64) + ".invalid";
        String host = ("a".repeat(63) + ".").repeat(4) + "invalid";
        assertDenied(URL, label, "15432", "sigi4c");
        assertDenied(URL, host, "15432", "sigi4c");
    }

    private static void assertDenied(String requested, String host, String port, String service) {
        assertThatThrownBy(() -> Sigi4cDestinationPolicy.authorize(requested, host, port, service))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("El destino JDBC de SIGI4C no esta autorizado.");
    }
}

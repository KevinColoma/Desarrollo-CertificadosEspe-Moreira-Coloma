package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;

class ReceptionProfileIsolationTest {
    @ParameterizedTest @ValueSource(strings = {"mock", "wso2"})
    void noReceptionControllerIsDiscoveredInRegularProfiles(String profile) {
        var environment = new MockEnvironment(); environment.setActiveProfiles(profile);
        var scanner = new ClassPathScanningCandidateComponentProvider(true, environment);
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.controller.reception")).isEmpty();
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.service.reception")).isEmpty();
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.repository.reception")).isEmpty();
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.controller.administration")).isEmpty();
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.service.administration")).isEmpty();
        assertThat(scanner.findCandidateComponents("ec.edu.espe.sigi.certificates.core.repository.administration")).isEmpty();
    }
}

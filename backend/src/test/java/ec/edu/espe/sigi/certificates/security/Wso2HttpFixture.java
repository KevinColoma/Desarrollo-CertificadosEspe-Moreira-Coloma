package ec.edu.espe.sigi.certificates.security;

import org.springframework.boot.autoconfigure.security.oauth2.resource.OAuth2ResourceServerProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.SimpleRequestExpectationManager;
import org.springframework.web.client.RestTemplate;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Todas las instancias de RestTemplate usan un transporte simulado, sin sockets. */
final class Wso2HttpFixture {

    static final String INTROSPECTION = "https://identity.example.invalid/introspect";
    static final String USERINFO = "https://identity.example.invalid/userinfo";
    static final String PERSONAL = "https://identity.example.invalid/personal-info";
    static final String TOKEN = "synthetic-bearer";
    static final String ACTIVE = """
            {"active":true,"sub":"subject-one","client_id":"frontend","roles":["reader"]}
            """;

    private final SimpleRequestExpectationManager expectations = new SimpleRequestExpectationManager();
    final MockRestServiceServer server = MockRestServiceServer.bindTo(new RestTemplate()).build(expectations);
    final RestTemplateBuilder builder = new RestTemplateBuilder().additionalCustomizers(
            template -> MockRestServiceServer.bindTo(template).build(expectations));
    final OAuth2ResourceServerProperties properties = new OAuth2ResourceServerProperties();

    Wso2HttpFixture() {
        properties.getOpaquetoken().setIntrospectionUri(INTROSPECTION);
        properties.getOpaquetoken().setClientId("synthetic-client");
        properties.getOpaquetoken().setClientSecret("synthetic-placeholder");
    }

    CustomOpaqueTokenIntrospector introspector() {
        return new CustomOpaqueTokenIntrospector(builder, properties, true, "frontend", USERINFO, PERSONAL);
    }

    void introspection(String json) {
        server.expect(requestTo(INTROSPECTION)).andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    void get(String url, String json) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + TOKEN))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    void unavailable(String url) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY)
                        .body("synthetic-sensitive-body " + TOKEN).contentType(MediaType.TEXT_PLAIN));
    }

    void absent(String url) {
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NO_CONTENT));
    }
}

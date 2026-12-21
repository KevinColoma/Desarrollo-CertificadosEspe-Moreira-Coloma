/**
 * Archivo: Sigi4cOperationalWebContext.java. Modulo: certificados.
 * Lista cerrada MVC/seguridad del laboratorio, sin autoconfiguracion ni escaneo historico.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import ec.edu.espe.sigi.certificates.config.AuthModeGuard;
import ec.edu.espe.sigi.certificates.config.GlobalExceptionHandler;
import ec.edu.espe.sigi.certificates.config.MockSecurityConfig;
import ec.edu.espe.sigi.certificates.core.controller.identity.MeController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestCommandController;
import ec.edu.espe.sigi.certificates.core.controller.requests.InternalRequestQueryController;
import ec.edu.espe.sigi.certificates.core.controller.research.ParticipationController;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestCommandService;
import ec.edu.espe.sigi.certificates.core.service.requests.InternalRequestQueryService;
import ec.edu.espe.sigi.certificates.core.service.research.ParticipationQueryService;
import ec.edu.espe.sigi.certificates.security.MockIdentityService;
import ec.edu.espe.sigi.certificates.security.MockSessionController;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.Shutdown;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.boot.web.servlet.context.AnnotationConfigServletWebServerApplicationContext;
import org.springframework.boot.web.servlet.server.Session;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.support.DefaultLifecycleProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.InetAddress;
import java.time.Duration;
import java.util.Set;

// Configuracion lite: no es detectable por component scan del host habitual.
@EnableWebMvc
@Import({AuthModeGuard.class, MockSecurityConfig.class, MockSessionController.class, MeController.class,
        ParticipationController.class, InternalRequestQueryController.class, GlobalExceptionHandler.class})
class Sigi4cOperationalWebContext {

    static AnnotationConfigServletWebServerApplicationContext create(ConfigurableEnvironment environment,
            Sigi4cOperationalHttpHost.Services services, Sigi4cOperationalHttpHost.Gate gate, boolean writing) {
        var context = new AnnotationConfigServletWebServerApplicationContext();
        try {
            context.setEnvironment(environment);
            context.registerBean(MockIdentityService.class, services::identities, bd -> bd.setDestroyMethodName(""));
            context.registerBean(ParticipationQueryService.class, services::portfolio, bd -> bd.setDestroyMethodName(""));
            context.registerBean(InternalRequestQueryService.class, services::tracking, bd -> bd.setDestroyMethodName(""));
            if (writing) {
                context.registerBean(InternalRequestCommandService.class, services::registration,
                        bd -> bd.setDestroyMethodName(""));
                // Registro programatico, no un perfil combinado que el AuthModeGuard prohibe.
                context.registerBean(InternalRequestCommandController.class,
                        () -> new InternalRequestCommandController(services.registration(), context.getBean(ObjectMapper.class)));
            }
            context.registerBean("operationalRequestGate", FilterRegistrationBean.class, () -> {
                var registration = new FilterRegistrationBean<>(gate);
                registration.setOrder(Integer.MIN_VALUE);
                registration.addUrlPatterns("/*");
                return registration;
            });
            context.register(Sigi4cOperationalWebContext.class);
            return context; // Sin refresh: el orquestador ya es propietario antes de inicializar Tomcat.
        } catch (RuntimeException | Error failure) {
            context.close();
            throw failure;
        }
    }

    @Bean TomcatServletWebServerFactory webServerFactory(Environment env) throws Exception {
        var factory = new TomcatServletWebServerFactory(Integer.parseInt(env.getRequiredProperty("server.port")));
        factory.setAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
        factory.setShutdown(Shutdown.GRACEFUL);
        factory.getSession().setTimeout(Duration.ofMinutes(15));
        factory.getSession().setTrackingModes(Set.of(Session.SessionTrackingMode.COOKIE));
        factory.getSession().getCookie().setName(env.getRequiredProperty("server.servlet.session.cookie.name"));
        factory.getSession().getCookie().setHttpOnly(true);
        factory.getSession().getCookie().setSameSite(org.springframework.boot.web.server.Cookie.SameSite.STRICT);
        return factory;
    }

    @Bean DefaultLifecycleProcessor lifecycleProcessor() {
        var processor = new DefaultLifecycleProcessor();
        processor.setTimeoutPerShutdownPhase(10_000);
        return processor;
    }

    @Bean ObjectMapper objectMapper() {
        return new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @Bean WebMvcConfigurer jsonConverters(ObjectMapper mapper) {
        return new WebMvcConfigurer() {
            @Override
            public void extendMessageConverters(java.util.List<org.springframework.http.converter.HttpMessageConverter<?>> converters) {
                converters.stream().filter(MappingJackson2HttpMessageConverter.class::isInstance)
                        .map(MappingJackson2HttpMessageConverter.class::cast).forEach(c -> c.setObjectMapper(mapper));
            }
        };
    }

    @Bean DispatcherServlet dispatcherServlet() { return new DispatcherServlet(); }
    @Bean ServletRegistrationBean<DispatcherServlet> dispatcherRegistration(DispatcherServlet servlet) {
        var registration = new ServletRegistrationBean<>(servlet, "/");
        registration.setLoadOnStartup(1);
        return registration;
    }
    @Bean DelegatingFilterProxyRegistrationBean securityRegistration() {
        var registration = new DelegatingFilterProxyRegistrationBean("springSecurityFilterChain");
        registration.setOrder(-100);
        return registration;
    }
}

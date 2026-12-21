/**
 * Archivo: TutorFeedbackBrowserHost.java. Modulo: certificados.
 * Mismo host H2, puerto efimero exclusivo para pruebas sin intervenir servicios manuales.
 */
package ec.edu.espe.sigi.certificates.config.sigi4c;

import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.slf4j.LoggerFactory;

public final class TutorFeedbackBrowserHost {
    private TutorFeedbackBrowserHost() {}
    public static void main(String[] args) {
        if(args.length!=0) throw new IllegalArgumentException("No arguments accepted.");
        var context=Sigi4cDemoHost.start(new String[]{Sigi4cDemoHost.PDF_ENABLE},new StandardEnvironment(),0);
        LoggerFactory.getLogger(TutorFeedbackBrowserHost.class).info("TUTOR_DEMO_PORT={}",
                ((ServletWebServerApplicationContext)context).getWebServer().getPort());
    }
}

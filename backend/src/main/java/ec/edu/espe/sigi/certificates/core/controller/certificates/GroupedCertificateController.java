/**
 * Archivo: GroupedCertificateController.java. Modulo: certificados.
 * POST sintetico protegido por sesion/CSRF; responde un unico PDF sin solicitud previa.
 */
package ec.edu.espe.sigi.certificates.core.controller.certificates;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.json.JsonMapper;
import ec.edu.espe.sigi.certificates.core.dto.certificates.GroupedCertificateRequestDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.service.certificates.GroupedCertificateService;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping(GroupedCertificateController.PATH)
public class GroupedCertificateController {
    public static final String PATH = "/api/v1.0/private/me/grouped-certificates";
    private final GroupedCertificateService service;
    private final ObjectReader reader = JsonMapper.builder()
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT, DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION).build()
            .readerFor(GroupedCertificateRequestDTO.class);

    public GroupedCertificateController(GroupedCertificateService service) { this.service = service; }

    @PostMapping(value = "/preview", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> preview(@RequestBody byte[] body) {
        var selection = selection(body);
        byte[] bytes = service.preview(selection);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Certificate-Document-Mode", "preview")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename("vista-previa-certificado.pdf").build().toString())
                .body(bytes);
    }

    @PostMapping(value = "/generate", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<byte[]> generate(@RequestBody byte[] body) {
        var selection = selection(body);
        var result = service.generate(selection);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Certificate-Id", Long.toString(result.id()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("certificado-agrupado-" + result.id() + ".pdf").build().toString())
                .body(result.pdf());
    }

    @GetMapping(value = "/{groupedId}/pdf")
    public ResponseEntity<byte[]> existing(@PathVariable long groupedId) {
        var result = service.existing(groupedId);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_PDF)
                .header("X-Content-Type-Options", "nosniff")
                .header("X-Certificate-Id", Long.toString(result.id()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename("certificado-agrupado-" + result.id() + ".pdf").build().toString())
                .body(result.pdf());
    }

    private java.util.List<Long> selection(byte[] body) {
        GroupedCertificateRequestDTO input;
        try {
            if (body.length > 4096) throw new BusinessException("Selección demasiado grande.");
            input = reader.readValue(body);
        } catch (java.io.IOException failure) {
            throw new BusinessException("Envía únicamente una lista de participaciones válidas.");
        }
        if (input == null || input.participationIds() == null) {
            throw new BusinessException("Selecciona las participaciones.");
        }
        return input.participationIds();
    }

    @ExceptionHandler(PdfGenerationException.class)
    ResponseEntity<Void> pdfFailure() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore()).build();
    }
}

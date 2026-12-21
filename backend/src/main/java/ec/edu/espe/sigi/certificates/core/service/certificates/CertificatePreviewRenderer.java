/**
 * Archivo: CertificatePreviewRenderer.java. Modulo: certificados.
 * Renderiza solo una vista tecnica HTML versionada, sin firma o validez institucional.
 * Pieza pura, sin bean, endpoint, conexion, persistencia ni motor PDF productivo.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.HashMap;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CertificatePreviewRenderer {

    private static final String TEMPLATE = "/certificates/preview/metadata-v1.html";
    private static final Pattern TOKEN = Pattern.compile("\\{\\{([a-zA-Z]+)\\}\\}");
    private static final String HTML = loadTemplate(TEMPLATE);
    private static final String DEMO_HTML = loadTemplate("/certificates/preview/research-demo-v4.html");
    private static final String EXTERNAL_HTML = DEMO_HTML.replace("data-template-version=\"research-demo-v4\"",
            "data-template-version=\"research-demo-v4-external-state-v1\"");
    private static final String GROUP_HTML = loadTemplate("/certificates/preview/research-demo-v5.html");
    private static final String GROUP_ITEM = """
            <main class="{{pageClass}}">
              <table class="header"><tbody><tr>
                <td class="logo"><img src="sigi-preview:institution-logo" alt="ESPE" /></td>
                <td>PARTICIPACIÓN EN INVESTIGACIÓN</td>
                <td class="unit">UNIDAD DE GESTIÓN DE<br />LA INVESTIGACIÓN (UGI)</td>
              </tr></tbody></table>
              <p class="crest"><img src="sigi-preview:crest" alt="Escudo ESPE" /></p>
              <p class="institution">UNIVERSIDAD DE LAS FUERZAS ARMADAS ESPE</p>
              <h1>CERTIFICADO</h1>
              <p class="intro">A favor de:</p><p class="recipient">{{recipient}}</p>
              <p class="body">Según la información registrada, consta su participación en:</p>
              <p class="item-name">{{category}} · {{name}}</p>
              <p>Funciones desempeñadas: {{functions}}.</p>
              <p>Período de participación. {{period}}</p>
              <p>Estado de participación: {{participationStatus}}.</p>
              <p class="details">{{details}}</p>
              <p class="details">{{projects}}</p>
              <p class="date">Sangolquí, {{emissionDate}}</p>
              <p class="signature">Espacio reservado para firma<br />Nombre y cargo pendientes de confirmación</p>
              <p class="reference">Elemento {{position}} de {{total}} · Participación {{participationId}}</p>
            </main>
            """;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es"));

    public String render(CertificateDocumentMetadata metadata) {
        Objects.requireNonNull(metadata, "metadata");
        return substitute(HTML, metadataValues(metadata));
    }

    public String render(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        return render(metadata, context, false);
    }

    // Variante externa: mismo diseno v4, datos ampliados sin alterar la plantilla aprobada.
    public String renderExternal(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        return render(metadata, context, true);
    }

    private String render(CertificateDocumentMetadata metadata, CertificatePreviewContext context, boolean external) {
        var p = context.participation();
        if (p.participationId() != metadata.participationId()) {
            throw new IllegalArgumentException("Preview participation mismatch.");
        }
        var values = new HashMap<>(metadataValues(metadata));
        String subject = switch (p.category()) {
            case "PROYECTO" -> "el proyecto de investigación";
            case "LIBRO" -> "el libro";
            case "PUBLICACION" -> "la publicación";
            case "GRUPO" -> "el grupo de investigación";
            case "RED" -> "la red de investigación";
            default -> throw new IllegalArgumentException("Unknown preview category.");
        };
        values.put("recipient", context.recipientName());
        values.put("functions", p.functions().isEmpty() ? "No registradas"
                : p.functions().stream().map(Function::name).collect(Collectors.joining("; ")));
        // Solo fechas de PARTICIPACION; nunca usar la duracion del proyecto como sustituto.
        values.put("period", "Inicio: " + date(p.startDate()) + ". Fin: " + date(p.endDate()) + ".");
        values.put("details", categoryDetails(p.category(), p.directProject(), p.activity())
                + (external ? " · " + projectSummary(p) : ""));
        // Redaccion exclusiva de demostracion, no texto aprobado ni reconstruccion historica.
        values.put("body", "Según la información registrada, consta su participación en " + subject + " «" + p.name() + "».");
        values.put("emissionDate", DATE.format(metadata.issuedAt()));
        return substitute(external ? EXTERNAL_HTML : DEMO_HTML, values);
    }

    public String renderGrouped(GroupedCertificateDocument document) {
        var pages = new StringBuilder();
        for (int i = 0; i < document.items().size(); i++) {
            var item = document.items().get(i);
            var values = new HashMap<String, String>();
            values.put("pageClass", i == 0 ? "first-item" : "next-item");
            values.put("recipient", document.recipient());
            values.put("category", categoryLabel(item.category()));
            values.put("name", item.name());
            values.put("functions", item.functions().isEmpty() ? "No registradas"
                    : item.functions().stream().map(Function::name).collect(Collectors.joining("; ")));
            values.put("period", "Inicio: " + date(item.startDate()) + ". Fin: " + date(item.endDate()) + ".");
            values.put("participationStatus", item.participationStatus().replace('_', ' '));
            values.put("details", categoryDetails(item.category(), item.directProject(), item.activity()));
            values.put("projects", projectSummary(item));
            values.put("emissionDate", DATE.format(document.issuedAt()));
            values.put("position", Integer.toString(i + 1));
            values.put("total", Integer.toString(document.items().size()));
            values.put("participationId", Long.toString(item.participationId()));
            pages.append(substitute(GROUP_ITEM, values));
        }
        // Solo el HTML generado arriba es insertado sin escape; nunca contenido HTML del cliente.
        return TOKEN.matcher(GROUP_HTML).replaceAll(match -> Matcher.quoteReplacement(
                switch (match.group(1)) {
                    case "pages" -> pages.toString();
                    case "identifier" -> escape(document.identifier());
                    default -> throw new IllegalArgumentException("Unknown grouped template token.");
                }));
    }

    private static String categoryLabel(String category) {
        return switch (category) {
            case "PROYECTO" -> "Proyecto de investigación";
            case "LIBRO" -> "Libro";
            case "PUBLICACION" -> "Publicación";
            case "GRUPO" -> "Grupo de investigación";
            case "RED" -> "Red de investigación";
            default -> throw new IllegalArgumentException("Unknown category.");
        };
    }

    private static String projectStatus(String status) {
        if (status == null || status.isBlank()) return "No registrado";
        String label = switch (status) {
            case "EN_EJECUCION" -> "En ejecución";
            case "EN_CIERRE" -> "En cierre";
            case "EN_PROCESO_DE_BAJA" -> "En proceso de baja";
            case "DADO_DE_BAJA" -> "Dado de baja";
            case "LIQUIDADO" -> "Liquidado";
            case "CERRADO" -> "Cerrado";
            case "CREADO" -> "Creado";
            case "OTRO" -> "Otro";
            default -> status.replace('_', ' ');
        };
        return label;
    }

    private static String projectSummary(ParticipationDetailResponseDTO item) {
        return item.directProject() != null
                ? "Estado del proyecto: " + projectStatus(item.directProject().status()) + "."
                : item.relatedProjects().isEmpty() ? "Sin proyectos vinculados."
                : "Proyectos vinculados: " + item.relatedProjects().stream().map(project ->
                        project.name() + " · Código: " + present(project.code())
                                + " · Estado del proyecto: " + projectStatus(project.status()))
                        .collect(Collectors.joining("; ")) + ".";
    }

    private static Map<String, String> metadataValues(CertificateDocumentMetadata metadata) {
        return Map.of(
                "requestId", Long.toString(metadata.requestId()),
                "participationId", Long.toString(metadata.participationId()),
                "certificateId", Long.toString(metadata.certificateId()),
                "identifier", metadata.identifier(),
                "requestedAt", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(metadata.requestedAt()),
                "issuedAt", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(metadata.issuedAt()));
    }

    private static String substitute(String template, Map<String, String> values) {
        // Un unico pase evita reinterpretar como token el contenido del identificador.
        return TOKEN.matcher(template).replaceAll(match -> Matcher.quoteReplacement(
                escape(Objects.requireNonNull(values.get(match.group(1)), "Unknown template token"))));
    }

    private static String present(Object value) {
        return value == null || value.toString().isBlank() ? "No registrado" : value.toString();
    }

    private static String date(LocalDateTime value) {
        return value == null ? "No registrado" : DATE.format(value)
                + (value.toLocalTime().equals(java.time.LocalTime.MIDNIGHT) ? ""
                : " a las " + value.toLocalTime().format(DateTimeFormatter.ISO_LOCAL_TIME));
    }

    private static String optional(String label, Object value) {
        return value == null || value.toString().isBlank() ? "" : " · " + label + ": " + value;
    }

    private static String categoryDetails(String category, DirectProject project, Activity activity) {
        if ("PROYECTO".equals(category)) {
            if (project == null || activity != null) throw new IllegalArgumentException("Preview project mismatch.");
            return "Código del proyecto: " + present(project.code());
        }
        if (project != null) throw new IllegalArgumentException("Preview activity mismatch.");
        if (activity == null) return "Datos específicos no registrados";
        var d = activity.categoryDetails();
        if (d == null) return "Datos específicos no registrados";
        if ("LIBRO".equals(category) && d instanceof BookDetails b) {
            return "ISBN: " + present(b.isbn()) + " · Editorial: " + present(b.publisher())
                    + optional("Edición", b.edition()) + optional("Idioma", b.language())
                    + (b.publicationDate() == null ? "" : optional("Publicación", date(b.publicationDate())));
        }
        if ("PUBLICACION".equals(category) && d instanceof PublicationDetails p) {
            return "DOI: " + present(p.doi()) + " · Revista: " + present(p.journal())
                    + optional("ISSN", p.issn())
                    + (p.publicationDate() == null ? "" : optional("Publicación", date(p.publicationDate())))
                    + optional("SJR", p.sjr()) + optional("Cuartil", p.quartile()) + optional("Índice H", p.hIndex());
        }
        if ("GRUPO".equals(category) && d instanceof GroupDetails g) {
            return "Código del grupo: " + present(g.code()) + optional("Estado del grupo", g.institutionalStatus());
        }
        if ("RED".equals(category) && d instanceof NetworkDetails n) {
            return "Alcance de la red: " + present(n.scope()) + optional("Estado de la red", n.institutionalStatus());
        }
        throw new IllegalArgumentException("Preview category mismatch.");
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String loadTemplate(String path) {
        try (var stream = CertificatePreviewRenderer.class.getResourceAsStream(path)) {
            if (stream == null) {
                throw new IllegalStateException("Certificate preview template is missing.");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            throw new IllegalStateException("Certificate preview template could not be read.", error);
        }
    }
}

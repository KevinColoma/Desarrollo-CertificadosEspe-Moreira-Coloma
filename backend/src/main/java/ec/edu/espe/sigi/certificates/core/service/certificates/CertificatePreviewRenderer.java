/**
 * Archivo: CertificatePreviewRenderer.java. Modulo: certificados.
 * Renderiza solo una vista tecnica HTML versionada, sin firma o validez institucional.
 * Pieza pura, sin bean, endpoint, conexion, persistencia ni motor PDF productivo.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateDocumentMetadata;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificatePreviewContext;
import ec.edu.espe.sigi.certificates.core.model.certificates.CertificateSigner;
import ec.edu.espe.sigi.certificates.core.model.certificates.GroupedCertificateDocument;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.HashMap;
import java.util.stream.Collectors;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CertificatePreviewRenderer {

    private static final String TEMPLATE = "/certificates/preview/metadata-v1.html";
    private static final Pattern TOKEN = Pattern.compile("\\{\\{([a-zA-Z]+)\\}\\}");
    private static final String HTML = loadTemplate(TEMPLATE);
    private static final String DEMO_HTML = loadTemplate("/certificates/preview/research-demo-v4.html");
    private static final String V6_HTML = loadTemplate("/certificates/preview/research-demo-v6.html");
    private final Supplier<String> v6Template;
    private static final String V6_HEADER = """
            <table class="header"><tbody><tr>
              <td class="logo"><img src="sigi-preview:institution-logo" alt="ESPE" /></td>
              <td>PARTICIPACIÓN EN INVESTIGACIÓN</td>
              <td class="unit">UNIDAD DE GESTIÓN DE<br />LA INVESTIGACIÓN (UGI)</td>
            </tr></tbody></table>
            <p class="crest"><img src="sigi-preview:crest" alt="Escudo ESPE" /></p>
            <p class="institution">UNIVERSIDAD DE LAS FUERZAS ARMADAS ESPE</p>
            <h1>CERTIFICADO</h1>
            """;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es"));

    public CertificatePreviewRenderer() {
        this(() -> V6_HTML);
    }

    public CertificatePreviewRenderer(Supplier<String> v6Template) {
        this.v6Template = Objects.requireNonNull(v6Template, "v6Template");
    }

    public String render(CertificateDocumentMetadata metadata) {
        Objects.requireNonNull(metadata, "metadata");
        return substitute(HTML, metadataValues(metadata));
    }

    public String render(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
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
        values.put("details", categoryDetails(p.category(), p.directProject(), p.activity()));
        // Redaccion exclusiva de demostracion, no texto aprobado ni reconstruccion historica.
        values.put("body", "Según la información registrada, consta su participación en " + subject + " «" + p.name() + "».");
        values.put("emissionDate", DATE.format(metadata.issuedAt()));
        return substitute(DEMO_HTML, values);
    }

    // Variante externa v6: certificacion textual y tabla ejecutiva de un registro.
    public String renderExternal(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        return renderV6External(metadata, context, false);
    }

    public String renderExternalPreview(CertificateDocumentMetadata metadata, CertificatePreviewContext context) {
        return renderV6External(metadata, context, true);
    }

    private String renderV6External(CertificateDocumentMetadata metadata, CertificatePreviewContext context, boolean preview) {
        var p = context.participation();
        if (p.participationId() != metadata.participationId()) {
            throw new IllegalArgumentException("Preview participation mismatch.");
        }
        return renderV6Document(metadata.identifier(), context.recipientName(), context.department(),
                metadata.issuedAt(), List.of(p), context.signer(), preview);
    }

    public String renderGrouped(GroupedCertificateDocument document) {
        return renderV6Document(document.identifier(), document.recipient(), document.department(),
                document.issuedAt(), document.items(), document.signer(), false);
    }

    public String renderGroupedPreview(GroupedCertificateDocument document) {
        return renderV6Document("VISTA PREVIA (identificador pendiente)", document.recipient(), document.department(),
                document.issuedAt(), document.items(), document.signer(), true);
    }

    private String renderV6Document(String identifier, String recipient, String department, OffsetDateTime issuedAt,
                                    List<ParticipationDetailResponseDTO> items, CertificateSigner signer, boolean preview) {
        var rows = new StringBuilder();
        var counts = new LinkedHashMap<String, Integer>();
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            rows.append(v6Row(i + 1, item, i % 2 == 1));
            counts.merge(v6CategoryLabel(item.category()), 1, Integer::sum);
        }
        var content = new StringBuilder(4096);
        content.append("<main data-template-version=\"research-demo-v6\">").append(V6_HEADER);
        if (preview) content.append("<p class=\"watermark\">VISTA PREVIA — SIN VALIDEZ INSTITUCIONAL</p>");
        content.append("<p class=\"certify\">Se certifica que <strong>").append(escape(recipient))
                .append("</strong>, ").append(escape(docentePhrase(department)))
                .append(", registra las siguientes actividades de investigación:</p>");
        content.append("<p class=\"summary\">Total de registros: ").append(items.size())
                .append(" (").append(escape(v6Summary(counts))).append(").</p>");
        content.append("<table class=\"records\"><thead><tr>")
                .append("<th class=\"col-num num\">N.º</th><th class=\"col-type\">Tipo</th>")
                .append("<th class=\"col-title\">Registro</th><th class=\"col-features\">Características</th>")
                .append("<th class=\"col-part\">Participación</th></tr></thead><tbody>")
                .append(rows).append("</tbody></table>");
        content.append("<div class=\"signature-area\">")
                .append("<p class=\"place-date\">Sangolquí, ").append(escape(DATE.format(issuedAt))).append("</p>")
                .append("<div class=\"signature-block\">");
        if (signer == null) {
            content.append("<div class=\"signature-placeholder\">Firma por confirmar</div>")
                    .append("<p class=\"signer-name\">Dirección de Investigación</p>")
                    .append("<p class=\"signer-role\">Director(a) de Investigación</p>");
        } else {
            content.append(preview
                    ? "<div class=\"signature-placeholder\">Firma pendiente de adjuntar en la descarga</div>"
                    : "<p><img class=\"signature-image\" src=\"sigi-preview:signature\" alt=\"Firma\" /></p>");
            content.append("<p class=\"signer-name\">").append(escape(signer.name())).append("</p>")
                    .append("<p class=\"signer-role\">").append(escape(signer.role())).append("</p>")
                    .append("<p class=\"signed-date\">Fecha de firma: ")
                    .append(escape(DATE.format(signer.signedAt()))).append("</p>");
        }
        content.append("</div>");
        content.append("<p class=\"reference\">Documento de demostración · ")
                .append(escape(identifier)).append(" · ").append(items.size()).append(" registro(s)</p>")
                .append("</div></main>");
        String notice = preview ? "VISTA PREVIA · SIN VALIDEZ INSTITUCIONAL"
                : "DOCUMENTO DE DEMOSTRACIÓN · SIN VALIDEZ INSTITUCIONAL";
        String density = items.size() > 12 ? "compact" : "standard";
        String template = v6Template.get();
        if (template == null || !template.contains("{{content}}") || !template.contains("{{footerNotice}}")
                || !template.contains("{{identifier}}") || !template.contains("{{density}}")) {
            throw new IllegalArgumentException("Invalid certificate template.");
        }
        return TOKEN.matcher(template).replaceAll(match -> Matcher.quoteReplacement(switch (match.group(1)) {
            case "content" -> content.toString();
            case "footerNotice" -> escape(notice);
            case "identifier" -> escape(identifier);
            case "density" -> density;
            default -> throw new IllegalArgumentException("Unknown certificate template token.");
        }));
    }

    private static String docentePhrase(String department) {
        return department == null || department.isBlank() ? "docente" : "docente del departamento de " + department.trim();
    }

    private static String v6CategoryLabel(String category) {
        return switch (category) {
            case "PROYECTO" -> "Proyecto";
            case "LIBRO" -> "Libro";
            case "PUBLICACION" -> "Publicación (artículo)";
            case "GRUPO" -> "Grupo de investigación";
            case "RED" -> "Red de investigación";
            default -> throw new IllegalArgumentException("Unknown preview category.");
        };
    }

    private static String v6Summary(Map<String, Integer> counts) {
        if (counts.isEmpty()) return "";
        var parts = new java.util.ArrayList<String>();
        counts.forEach((label, count) -> parts.add(count + " "
                + (count == 1 ? label.toLowerCase(Locale.ROOT) : v6Plural(label))));
        if (parts.size() == 1) return parts.get(0);
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " y " + parts.get(parts.size() - 1);
    }

    private static String v6Plural(String label) {
        return switch (label) {
            case "Proyecto" -> "proyectos";
            case "Libro" -> "libros";
            case "Publicación (artículo)" -> "publicaciones (artículos)";
            case "Grupo de investigación" -> "grupos de investigación";
            case "Red de investigación" -> "redes de investigación";
            default -> label.toLowerCase(Locale.ROOT);
        };
    }

    private static String v6Row(int position, ParticipationDetailResponseDTO item, boolean alternate) {
        var functions = item.functions().isEmpty() ? "No registradas"
                : item.functions().stream().map(Function::name).collect(Collectors.joining("; "));
        var participation = "<div class=\"line\">Funciones: " + escape(functions) + "</div>"
                + "<div class=\"line\">Período: "
                + escape("Inicio: " + date(item.startDate()) + " · Fin: " + date(item.endDate())) + "</div>"
                + "<div class=\"line\">Estado de la participación: "
                + escape(present(item.participationStatus()).replace('_', ' ')) + "</div>";
        return "<tr" + (alternate ? " class=\"alt\"" : "") + "><td class=\"num\">" + position + "</td>"
                + "<td>" + escape(v6CategoryLabel(item.category())) + "</td>"
                + "<td><div class=\"record-title\">" + escape(item.name()) + "</div></td>"
                + "<td>" + v6Features(item) + "</td><td>" + participation + "</td></tr>\n";
    }

    private static String v6Features(ParticipationDetailResponseDTO item) {
        var category = item.category();
        var html = new StringBuilder();
        if ("PROYECTO".equals(category)) {
            var project = item.directProject();
            if (project == null || item.activity() != null) throw new IllegalArgumentException("Preview project mismatch.");
            line(html, "Código del proyecto: " + present(project.code()));
            line(html, "Estado del proyecto: " + projectStatus(project.status()) + ".");
        } else {
            if (item.directProject() != null) throw new IllegalArgumentException("Preview activity mismatch.");
            var activity = item.activity();
            if (activity == null || activity.categoryDetails() == null) {
                line(html, "Datos específicos no registrados");
            } else {
                var d = activity.categoryDetails();
                if ("LIBRO".equals(category) && d instanceof BookDetails b) {
                    line(html, "ISBN: " + present(b.isbn()));
                    line(html, "Editorial: " + present(b.publisher()) + optional("Edición", b.edition())
                            + optional("Idioma", b.language()));
                    if (b.publicationDate() != null) line(html, "Fecha de publicación: " + date(b.publicationDate()));
                } else if ("PUBLICACION".equals(category) && d instanceof PublicationDetails p) {
                    line(html, "Revista: " + present(p.journal()));
                    line(html, "DOI: " + present(p.doi()) + optional("ISSN", p.issn()));
                    line(html, "Cuartil: " + present(p.quartile()) + optional("SJR", p.sjr())
                            + optional("Índice H", p.hIndex()));
                    if (p.publicationDate() != null) line(html, "Fecha de publicación: " + date(p.publicationDate()));
                } else if ("GRUPO".equals(category) && d instanceof GroupDetails g) {
                    line(html, "Código del grupo: " + present(g.code()));
                    line(html, "Estado institucional: " + present(g.institutionalStatus()));
                } else if ("RED".equals(category) && d instanceof NetworkDetails n) {
                    line(html, "Alcance de la red: " + present(n.scope()));
                    line(html, "Estado institucional: " + present(n.institutionalStatus()));
                } else {
                    throw new IllegalArgumentException("Preview category mismatch.");
                }
            }
            if (item.relatedProjects().isEmpty()) {
                line(html, "Sin proyectos vinculados.");
            } else {
                var projects = item.relatedProjects().stream().map(pr -> pr.name() + " (Código: " + present(pr.code())
                                + " · Estado del proyecto: " + projectStatus(pr.status()) + ")")
                        .collect(Collectors.joining("; "));
                line(html, "Proyectos vinculados: " + projects);
            }
        }
        return html.toString();
    }

    private static void line(StringBuilder html, String text) {
        html.append("<div class=\"line\">").append(escape(text)).append("</div>");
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

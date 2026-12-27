/**
 * Archivo: JdbcExternalCertificateSource.java. Modulo: certificados.
 * Proyeccion actual del certificado externo sobre CERTIFICADOS; nunca suplanta al titular.
 */
package ec.edu.espe.sigi.certificates.core.repository.administration;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO;
import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.model.certificates.*;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static ec.edu.espe.sigi.certificates.core.repository.administration.JdbcExternalReviewRepository.*;

final class JdbcExternalCertificateSource {
    private final JdbcTemplate jdbc;

    JdbcExternalCertificateSource(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    ExternalReviewRepository.PdfSource find(long caseId, long requestId, long actorId) {
        return find(caseId, requestId, actorId, true);
    }

    ExternalReviewRepository.PdfSource findPending(long caseId, long requestId, long analystId) {
        return find(caseId, requestId, analystId, false);
    }

    private ExternalReviewRepository.PdfSource find(long caseId, long requestId, long analystId, boolean emitted) {
        var functions = jdbc.query("SELECT f.funcion, f.descripcion" + FROM
                + " JOIN CERTIFICADOS.PARTICIPACION_FUNCION f ON f.id_participacion = p.id_participacion WHERE "
                + SCOPE + " ORDER BY f.funcion",
                (rs, row) -> new Function(rs.getString(1), rs.getString(2)), caseId, requestId, analystId);
        var related = jdbc.query("SELECT pr.id_proyecto, pr.codigo, pr.nombre, pr.estado, ap.observacion" + FROM
                + " JOIN CERTIFICADOS.ACTIVIDAD_PROYECTO ap ON ap.id_actividad = p.id_actividad"
                + " JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = ap.id_proyecto WHERE "
                + SCOPE + " ORDER BY pr.id_proyecto", (rs, row) -> new RelatedProject(rs.getLong(1),
                rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)), caseId, requestId, analystId);
        var rows = jdbc.query("""
                SELECT s.fecha_solicitud, s.id_participacion, cert.id_certificado, cert.identificador, cert.fecha_emision,
                  cert.id_director_firmante AS director_signer_id,
                  titular.nombres, titular.apellidos, titular.departamento,
                  firmante.nombres firmante_nombres, firmante.apellidos firmante_apellidos, confirmacion.confirmed_at,
                  p.estado, p.observacion, p.fecha_inicio_participacion, p.fecha_fin_participacion,
                  pr.id_proyecto, pr.codigo, pr.nombre proyecto, pr.estado estado_proyecto,
                  pr.fecha_inicio, pr.fecha_fin, pr.fecha_liquidacion, pr.observacion_estado,
                  a.id_actividad, a.categoria, a.nombre actividad, a.descripcion,
                  l.id_libro, l.isbn, l.editorial, l.edicion, l.idioma, l.fecha_publicacion fecha_libro,
                  u.id_publicacion, u.doi, u.revista, u.fecha_publicacion fecha_publicacion, u.sjr, u.cuartil,
                  u.h_index, u.issn,
                  g.id_grupo, g.codigo codigo_grupo, g.estado_institucional estado_grupo,
                  red.id_red, red.alcance, red.estado_institucional estado_red
                """ + FROM + """
                 JOIN CERTIFICADOS.PERSONA titular ON titular.id_persona = s.id_persona
                 LEFT JOIN CERTIFICADOS.CERTIFICADO cert ON cert.id_solicitud = s.id_solicitud
                 LEFT JOIN CERTIFICADOS.CONFIRMACION_FIRMA confirmacion ON confirmacion.id_solicitud = s.id_solicitud
                 LEFT JOIN CERTIFICADOS.DIRECTOR_FIRMANTE director ON director.id_director_firmante = cert.id_director_firmante
                 LEFT JOIN CERTIFICADOS.PERSONA firmante ON firmante.id_persona = director.id_persona
                 LEFT JOIN CERTIFICADOS.PROYECTO_INVESTIGACION pr ON pr.id_proyecto = p.id_proyecto
                 LEFT JOIN CERTIFICADOS.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad = p.id_actividad
                 LEFT JOIN CERTIFICADOS.LIBRO l ON l.id_actividad = a.id_actividad AND a.categoria = 'LIBRO'
                 LEFT JOIN CERTIFICADOS.PUBLICACION u ON u.id_actividad = a.id_actividad AND a.categoria = 'PUBLICACION'
                 LEFT JOIN CERTIFICADOS.GRUPO_INVESTIGACION g ON g.id_actividad = a.id_actividad AND a.categoria = 'GRUPO'
                 LEFT JOIN CERTIFICADOS.RED_INVESTIGACION red ON red.id_actividad = a.id_actividad AND a.categoria = 'RED'
                 WHERE
                """ + (emitted ? " s.estado = 'EMITIDA' AND cert.id_certificado IS NOT NULL "
                        : " s.estado = 'APROBADA' AND cert.id_certificado IS NULL ") + " AND " + SCOPE,
                (rs, row) -> {
                    var project = nullableLong(rs, "id_proyecto");
                    var activityId = nullableLong(rs, "id_actividad");
                    String category = project != null ? "PROYECTO" : rs.getString("categoria");
                    if (project != null && activityId != null) {
                        throw new IllegalStateException("Ambiguous participation source.");
                    }
                    var direct = project == null ? null : new DirectProject(project, rs.getString("codigo"),
                            rs.getString("proyecto"), rs.getString("estado_proyecto"),
                            dateOrNull(rs, "fecha_inicio"), dateOrNull(rs, "fecha_fin"),
                            dateOrNull(rs, "fecha_liquidacion"), rs.getString("observacion_estado"));
                    var activity = activityId == null ? null : new Activity(activityId, rs.getString("actividad"),
                            rs.getString("descripcion"), details(rs, category));
                    var participation = new ParticipationDetailResponseDTO(rs.getLong("id_participacion"), category,
                            rs.getString(project != null ? "proyecto" : "actividad"),
                            rs.getString("estado"), dateOrNull(rs, "fecha_inicio_participacion"),
                            dateOrNull(rs, "fecha_fin_participacion"), rs.getString("observacion"),
                            functions, direct, activity, related);
                    var zone = ZoneId.of("America/Guayaquil");
                    var certificate = rs.getObject("id_certificado");
                    var certificateId = certificate == null ? requestId : rs.getLong("id_certificado");
                    var identifier = rs.getString("identificador") == null ? "PENDIENTE-DE-FIRMA"
                            : rs.getString("identificador");
                    var issued = dateOrNull(rs, "fecha_emision");
                    if (issued == null) {
                        issued = date(rs, "fecha_solicitud");
                    }
                    var metadata = new CertificateDocumentMetadata(requestId, participation.participationId(),
                            certificateId, identifier, date(rs, "fecha_solicitud").atZone(zone).toOffsetDateTime(),
                            issued.atZone(zone).toOffsetDateTime());
                    var confirmedAt = dateOrNull(rs, "confirmed_at");
                    var signerName = rs.getString("firmante_nombres") == null ? null
                            : rs.getString("firmante_nombres") + " " + rs.getString("firmante_apellidos");
                    var signer = confirmedAt != null && signerName != null
                            ? new CertificateSigner(signerName, "Director de Investigación",
                            confirmedAt.atZone(zone).toOffsetDateTime(),
                            nullableLong(rs, "director_signer_id"))
                            : null;
                    return new ExternalReviewRepository.PdfSource(metadata, new CertificatePreviewContext(
                            rs.getString("nombres") + " " + rs.getString("apellidos"), participation,
                            rs.getString("departamento"), signer));
                }, caseId, requestId, analystId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static CategoryDetails details(ResultSet rs, String category) throws SQLException {
        return switch (category) {
            case "LIBRO" -> rs.getObject("id_libro") == null ? null : new BookDetails(rs.getLong("id_libro"),
                    rs.getString("isbn"), rs.getString("editorial"), rs.getString("edicion"),
                    rs.getString("idioma"), dateOrNull(rs, "fecha_libro"));
            case "PUBLICACION" -> rs.getObject("id_publicacion") == null ? null : new PublicationDetails(
                    rs.getLong("id_publicacion"), rs.getString("doi"), rs.getString("revista"),
                    dateOrNull(rs, "fecha_publicacion"), rs.getBigDecimal("sjr"), rs.getString("cuartil"),
                    nullableLong(rs, "h_index"), rs.getString("issn"));
            case "GRUPO" -> rs.getObject("id_grupo") == null ? null : new GroupDetails(rs.getLong("id_grupo"),
                    rs.getString("codigo_grupo"), rs.getString("estado_grupo"));
            case "RED" -> rs.getObject("id_red") == null ? null : new NetworkDetails(rs.getLong("id_red"),
                    rs.getString("alcance"), rs.getString("estado_red"));
            default -> null;
        };
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static LocalDateTime date(ResultSet rs, String name) throws SQLException {
        var value = rs.getTimestamp(name);
        if (value == null) {
            throw new SQLException("Required date is missing.");
        }
        return value.toLocalDateTime();
    }

    private static LocalDateTime dateOrNull(ResultSet rs, String name) throws SQLException {
        var value = rs.getTimestamp(name);
        return value == null ? null : value.toLocalDateTime();
    }
}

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

/** Proyeccion actual sintetica, no reconstruccion institucional/historica. Nunca suplanta al titular. */
final class JdbcExternalCertificateSource {
    private final JdbcTemplate jdbc;
    JdbcExternalCertificateSource(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    ExternalReviewRepository.PdfSource find(long caseId,long requestId,long actorId) {
        var functions=jdbc.query("SELECT f.funcion,f.descripcion"+FROM
                +" JOIN SIGI4C_OWNER.PARTICIPACION_FUNCION f ON f.id_participacion=p.id_participacion WHERE "+SCOPE
                +" ORDER BY f.funcion",(rs,row) -> new Function(rs.getString(1),rs.getString(2)),caseId,requestId,actorId);
        var related=jdbc.query("SELECT pr.id_proyecto,pr.codigo,pr.nombre,pr.estado,ap.observacion"+FROM+"""
                 JOIN SIGI4C_OWNER.ACTIVIDAD_PROYECTO ap ON ap.id_actividad=p.id_actividad
                 JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION pr ON pr.id_proyecto=ap.id_proyecto WHERE
                """+SCOPE+" ORDER BY pr.id_proyecto",(rs,row) -> new RelatedProject(rs.getLong(1),rs.getString(2),
                rs.getString(3),rs.getString(4),rs.getString(5)),caseId,requestId,actorId);
        var rows=jdbc.query("""
                SELECT s.fecha_solicitud,s.id_participacion,cert.id_certificado,cert.identificador,cert.fecha_emision,
                  titular.nombres,titular.apellidos,p.estado,p.observacion,p.fecha_inicio_participacion,p.fecha_fin_participacion,
                  pr.id_proyecto,pr.codigo,pr.nombre proyecto,pr.estado estado_proyecto,
                  pr.fecha_inicio,pr.fecha_fin,pr.fecha_liquidacion,pr.observacion_estado,
                  a.id_actividad,a.categoria,a.nombre actividad,a.descripcion,
                  l.id_libro,l.isbn,l.editorial,l.edicion,l.idioma,l.fecha_publicacion fecha_libro,
                  u.id_publicacion,u.doi,u.revista,u.fecha_publicacion fecha_publicacion,u.sjr,u.cuartil,u.h_index,u.issn,
                  g.id_grupo,g.codigo codigo_grupo,g.estado_institucional estado_grupo,
                  red.id_red,red.alcance,red.estado_institucional estado_red
                """+FROM+"""
                 JOIN SIGI4C_OWNER.PERSONA titular ON titular.id_persona=s.id_persona
                 JOIN SIGI4C_OWNER.CERTIFICADO cert ON cert.id_solicitud=s.id_solicitud
                 LEFT JOIN SIGI4C_OWNER.PROYECTO_INVESTIGACION pr ON pr.id_proyecto=p.id_proyecto
                 LEFT JOIN SIGI4C_OWNER.ACTIVIDAD_CERTIFICABLE a ON a.id_actividad=p.id_actividad
                 LEFT JOIN SIGI4C_OWNER.LIBRO l ON l.id_actividad=a.id_actividad AND a.categoria='LIBRO'
                 LEFT JOIN SIGI4C_OWNER.PUBLICACION u ON u.id_actividad=a.id_actividad AND a.categoria='PUBLICACION'
                 LEFT JOIN SIGI4C_OWNER.GRUPO_INVESTIGACION g ON g.id_actividad=a.id_actividad AND a.categoria='GRUPO'
                 LEFT JOIN SIGI4C_OWNER.RED_INVESTIGACION red ON red.id_actividad=a.id_actividad AND a.categoria='RED'
                 WHERE s.estado='EMITIDA' AND
                """+SCOPE,(rs,row) -> {
            var project=rs.getObject("id_proyecto",Long.class);
            var activityId=rs.getObject("id_actividad",Long.class);
            String category=project!=null ? "PROYECTO" : rs.getString("categoria");
            if(project!=null && activityId!=null) throw new IllegalStateException("Ambiguous participation source.");
            var direct=project==null ? null : new DirectProject(project,rs.getString("codigo"),rs.getString("proyecto"),
                    rs.getString("estado_proyecto"),date(rs,"fecha_inicio"),date(rs,"fecha_fin"),
                    date(rs,"fecha_liquidacion"),rs.getString("observacion_estado"));
            var activity=activityId==null ? null : new Activity(activityId,rs.getString("actividad"),rs.getString("descripcion"),details(rs,category));
            var participation=new ParticipationDetailResponseDTO(rs.getLong("id_participacion"),category,
                    project!=null ? rs.getString("proyecto") : rs.getString("actividad"),rs.getString("estado"),
                    date(rs,"fecha_inicio_participacion"),date(rs,"fecha_fin_participacion"),rs.getString("observacion"),
                    functions,direct,activity,related);
            var zone=ZoneId.of("America/Guayaquil");
            var metadata=new CertificateDocumentMetadata(requestId,participation.participationId(),
                    rs.getLong("id_certificado"),rs.getString("identificador"),
                    date(rs,"fecha_solicitud").atZone(zone).toOffsetDateTime(),date(rs,"fecha_emision").atZone(zone).toOffsetDateTime());
            return new ExternalReviewRepository.PdfSource(metadata,new CertificatePreviewContext(
                    rs.getString("nombres")+" "+rs.getString("apellidos"),participation));
        },caseId,requestId,actorId);
        return rows.isEmpty() ? null : rows.get(0);
    }
    private static CategoryDetails details(ResultSet rs,String category) throws SQLException {
        return switch(category) {
            case "LIBRO" -> rs.getObject("id_libro")==null ? null : new BookDetails(rs.getLong("id_libro"),rs.getString("isbn"),
                    rs.getString("editorial"),rs.getString("edicion"),rs.getString("idioma"),date(rs,"fecha_libro"));
            case "PUBLICACION" -> rs.getObject("id_publicacion")==null ? null : new PublicationDetails(rs.getLong("id_publicacion"),
                    rs.getString("doi"),rs.getString("revista"),date(rs,"fecha_publicacion"),rs.getBigDecimal("sjr"),
                    rs.getString("cuartil"),rs.getObject("h_index",Long.class),rs.getString("issn"));
            case "GRUPO" -> rs.getObject("id_grupo")==null ? null : new GroupDetails(rs.getLong("id_grupo"),
                    rs.getString("codigo_grupo"),rs.getString("estado_grupo"));
            case "RED" -> rs.getObject("id_red")==null ? null : new NetworkDetails(rs.getLong("id_red"),
                    rs.getString("alcance"),rs.getString("estado_red"));
            default -> null;
        };
    }
    private static LocalDateTime date(ResultSet rs,String name) throws SQLException {
        var value=rs.getTimestamp(name); return value==null ? null : value.toLocalDateTime();
    }
}

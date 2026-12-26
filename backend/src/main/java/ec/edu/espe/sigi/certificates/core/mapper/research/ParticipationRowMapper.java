/**
 * Archivo: ParticipationRowMapper.java. Modulo: certificados.
 * Convierte las proyecciones SQL JDBC a filas del portafolio y distingue ausencia de nulos.
 */
package ec.edu.espe.sigi.certificates.core.mapper.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationRows;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;

@Component
public class ParticipationRowMapper {

    private static final String PROJECT_STATUS_COLUMN = "project_status";

    public ParticipationRows.Summary summary(ResultSet row) throws SQLException {
        return new ParticipationRows.Summary(id(row, "participation_id"), text(row, "category"),
                text(row, "participation_name"), text(row, "participation_status"),
                date(row, "start_date"), date(row, "end_date"), text(row, PROJECT_STATUS_COLUMN));
    }

    public ParticipationRows.Detail detail(ResultSet row) throws SQLException {
        var summary = summary(row);
        return new ParticipationRows.Detail(summary, text(row, "participation_observation"),
                directProject(row), activity(row, summary.category()));
    }

    public ParticipationRows.Function function(ResultSet row) throws SQLException {
        return new ParticipationRows.Function(id(row, "participation_id"),
                text(row, "function_name"), text(row, "function_description"));
    }

    public RelatedProject relatedProject(ResultSet row) throws SQLException {
        return new RelatedProject(id(row, "project_id"), text(row, "project_code"), text(row, "project_name"),
                text(row, PROJECT_STATUS_COLUMN), text(row, "link_observation"));
    }

    private DirectProject directProject(ResultSet row) throws SQLException {
        Long projectId = id(row, "project_id");
        if (projectId == null) {
            return null;
        }
        return new DirectProject(projectId, text(row, "project_code"), text(row, "project_name"),
                text(row, PROJECT_STATUS_COLUMN), date(row, "project_start"), date(row, "project_end"),
                date(row, "settlement_date"), text(row, "status_observation"));
    }

    private Activity activity(ResultSet row, String category) throws SQLException {
        Long activityId = id(row, "activity_id");
        if (activityId == null) {
            return null;
        }
        return new Activity(activityId, text(row, "activity_name"), text(row, "activity_description"),
                categoryDetails(row, category));
    }

    private CategoryDetails categoryDetails(ResultSet row, String category) throws SQLException {
        Long detailId = id(row, "category_detail_id");
        if (detailId == null) {
            return null;
        }
        return switch (category) {
            case "LIBRO" -> new BookDetails(detailId, text(row, "isbn"), text(row, "publisher"),
                    text(row, "edition"), text(row, "book_language"), date(row, "book_date"));
            case "PUBLICACION" -> new PublicationDetails(detailId, text(row, "doi"), text(row, "journal"),
                    date(row, "publication_date"), row.getBigDecimal("sjr"), text(row, "quartile"),
                    id(row, "h_index"), text(row, "issn"));
            case "GRUPO" -> new GroupDetails(detailId, text(row, "group_code"), text(row, "group_status"));
            case "RED" -> new NetworkDetails(detailId, text(row, "network_scope"), text(row, "network_status"));
            default -> throw new IllegalStateException("Unexpected activity category.");
        };
    }

    private static Long id(ResultSet row, String alias) throws SQLException {
        long value = row.getLong(alias);
        return row.wasNull() ? null : value;
    }

    private static String text(ResultSet row, String alias) throws SQLException {
        return row.getString(alias);
    }

    private static LocalDateTime date(ResultSet row, String alias) throws SQLException {
        Timestamp value = row.getTimestamp(alias);
        return value == null ? null : value.toLocalDateTime();
    }
}

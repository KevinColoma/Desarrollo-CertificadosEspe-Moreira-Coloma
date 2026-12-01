/**
 * Archivo: ParticipationRowMapper.java. Modulo: certificados.
 * Convierte las proyecciones SQL y distingue una ficha ausente de sus campos nulos.
 */
package ec.edu.espe.sigi.certificates.core.mapper.research;

import ec.edu.espe.sigi.certificates.core.dto.research.ParticipationDetailResponseDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.research.ParticipationRows;
import jakarta.persistence.Tuple;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Component
public class ParticipationRowMapper {

    public ParticipationRows.Summary summary(Tuple row) {
        return new ParticipationRows.Summary(id(row, "participation_id"), text(row, "category"),
                text(row, "participation_name"), text(row, "participation_status"),
                date(row, "start_date"), date(row, "end_date"), text(row, "project_status"));
    }

    public ParticipationRows.Detail detail(Tuple row) {
        var summary = summary(row);
        return new ParticipationRows.Detail(summary, text(row, "participation_observation"),
                directProject(row), activity(row, summary.category()));
    }

    public ParticipationRows.Function function(Tuple row) {
        return new ParticipationRows.Function(id(row, "participation_id"),
                text(row, "function_name"), text(row, "function_description"));
    }

    public RelatedProject relatedProject(Tuple row) {
        return new RelatedProject(id(row, "project_id"), text(row, "project_code"), text(row, "project_name"),
                text(row, "project_status"), text(row, "link_observation"));
    }

    private DirectProject directProject(Tuple row) {
        Long projectId = id(row, "project_id");
        if (projectId == null) {
            return null;
        }
        return new DirectProject(projectId, text(row, "project_code"), text(row, "project_name"),
                text(row, "project_status"), date(row, "project_start"), date(row, "project_end"),
                date(row, "settlement_date"), text(row, "status_observation"));
    }

    private Activity activity(Tuple row, String category) {
        Long activityId = id(row, "activity_id");
        if (activityId == null) {
            return null;
        }
        return new Activity(activityId, text(row, "activity_name"), text(row, "activity_description"),
                categoryDetails(row, category));
    }

    private CategoryDetails categoryDetails(Tuple row, String category) {
        Long detailId = id(row, "category_detail_id");
        if (detailId == null) {
            return null;
        }
        return switch (category) {
            case "LIBRO" -> new BookDetails(detailId, text(row, "isbn"), text(row, "publisher"),
                    text(row, "edition"), text(row, "book_language"), date(row, "book_date"));
            case "PUBLICACION" -> new PublicationDetails(detailId, text(row, "doi"), text(row, "journal"),
                    date(row, "publication_date"), row.get("sjr", BigDecimal.class), text(row, "quartile"),
                    id(row, "h_index"), text(row, "issn"));
            case "GRUPO" -> new GroupDetails(detailId, text(row, "group_code"), text(row, "group_status"));
            case "RED" -> new NetworkDetails(detailId, text(row, "network_scope"), text(row, "network_status"));
            default -> throw new IllegalStateException("Unexpected activity category.");
        };
    }

    private static Long id(Tuple row, String alias) {
        return row.get(alias, Long.class);
    }

    private static String text(Tuple row, String alias) {
        return row.get(alias, String.class);
    }

    private static LocalDateTime date(Tuple row, String alias) {
        return row.get(alias, LocalDateTime.class);
    }
}

package ec.edu.espe.sigi.certificates.core.dto.administration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Contratos administrativos sin entidades JPA, firma o datos del recibo tecnico. */
public final class AdministrativeCaseDTO {
    private AdministrativeCaseDTO() {}
    public record Analyst(long personId, String name) {}
    public record Assignment(Long analystId) {}
    public record Case(long caseId, String subject, long personId, String applicantName,
                       LocalDateTime receivedAt, String state, Long analystId, String analystName,
                       Long assignerId, LocalDateTime assignedAt, LocalDateTime startedAt,LocalDateTime closedAt) {
        public Case(long caseId,String subject,long personId,String applicantName,LocalDateTime receivedAt,String state,
                    Long analystId,String analystName,Long assignerId,LocalDateTime assignedAt,LocalDateTime startedAt) {
            this(caseId,subject,personId,applicantName,receivedAt,state,analystId,analystName,assignerId,assignedAt,startedAt,null);
        }
    }
    public record Request(long requestId, long participationId, String state, String category,
                          String title, LocalDate startDate, LocalDate endDate, List<String> functions,
                          ExternalReviewDTO.Clarification clarification) {
        public Request(long requestId,long participationId,String state,String category,String title,LocalDate startDate,
                       LocalDate endDate,List<String> functions) {
            this(requestId,participationId,state,category,title,startDate,endDate,functions,null);
        }
    }
    public record Detail(Case caseInfo, String summary, List<Request> requests) {}
    public record Page(List<Case> content, long totalElements, int page, int size) {}
    public record CaseFilter(String query, String state, Long analystId, LocalDate from, LocalDate to) {}
}

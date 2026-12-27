package ec.edu.espe.sigi.certificates.core.dto.reception;

import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

/** Contratos de recepcion manual. No reciben actor, estado o IDs administrativos. */
public final class ReceptionDTO {
    private ReceptionDTO() {}
    public record Create(@NotNull @Positive Long personId,
                         @NotBlank @Email @Size(max = 254) String sender,
                         @NotBlank @Size(max = 255) String subject,
                         @NotBlank @Size(max = 1000) String summary,
                         @NotNull OffsetDateTime receivedAt,
                         @NotEmpty @Size(max = 20) List<@NotNull @Positive Long> participationIds) {}
    public record Participation(long participationId, String category, String title) {}
    public record Applicant(long personId, String identification, String name, List<Participation> participations) {}
    public record ApplicantCandidate(long personId, String identification, String teacherId, String name,
                                     String email, String department, long availableParticipations) {}
    public record Request(long requestId, long participationId, String state) {}
    public record Detail(long caseId, long personId, String applicantName, String sender, String subject,
                         String summary, LocalDateTime receivedAt, String state, List<Request> requests) {}
    public record Result(boolean created, Detail detail) {}
}

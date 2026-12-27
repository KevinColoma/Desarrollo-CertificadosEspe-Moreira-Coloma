package ec.edu.espe.sigi.certificates.core.service.administration;

import ec.edu.espe.sigi.certificates.core.dto.administration.AdministrativeCaseDTO.*;
import ec.edu.espe.sigi.certificates.core.repository.administration.AdministrativeCaseRepository;
import ec.edu.espe.sigi.certificates.core.exception.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import static ec.edu.espe.sigi.certificates.core.service.administration.AdministrativeCaseAccess.Scope;

/** Sin escaneo ni reglas de resolucion/emision; transiciones exclusivas del caso. */
public class AdministrativeCaseService {
    private final AdministrativeCaseRepository repository;
    private final AdministrativeCaseAccess access;
    private final TransactionTemplate write;
    private final TransactionTemplate read;
    private final Clock clock;
    private final ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications;
    public static class Conflict extends RuntimeException {
        public Conflict() { super("El caso cambió de estado o ya tiene otra asignación. Actualiza el detalle."); }
    }
    public AdministrativeCaseService(AdministrativeCaseRepository repository, AdministrativeCaseAccess access,
                                     PlatformTransactionManager manager, Clock clock) {
        this(repository, access, manager, clock, null);
    }
    public AdministrativeCaseService(AdministrativeCaseRepository repository, AdministrativeCaseAccess access,
                                     PlatformTransactionManager manager, Clock clock,
                                     ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort notifications) {
        this.repository=repository; this.access=access; this.clock=clock;
        this.notifications = notifications == null
                ? ec.edu.espe.sigi.certificates.core.service.notifications.NotificationPort.NO_OP : notifications;
        write=new TransactionTemplate(manager);
        read=new TransactionTemplate(manager); read.setReadOnly(true);
        read.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }
    public Page list(int page,int size) {
        return list(page, size, null);
    }
    public Page list(int page,int size,CaseFilter filter) {
        var scope=access.readScope();
        if(page<0 || size<1 || size>100) throw new BusinessException("La página o el tamaño no son válidos.");
        String query = filter == null ? null : filter.query();
        if (query != null) {
            query = query.trim();
            if (query.isEmpty()) query = null;
            if (query != null && query.length() > 120) {
                throw new BusinessException("La búsqueda admite hasta 120 caracteres.");
            }
        }
        String state = filter == null ? null : filter.state();
        if (state != null && !java.util.Set.of("RECIBIDO", "ASIGNADO", "EN_REVISION", "CERRADO").contains(state)) {
            throw new BusinessException("El estado del filtro no es válido.");
        }
        Long analystId = filter == null ? null : filter.analystId();
        if (analystId != null && analystId <= 0) {
            throw new BusinessException("El analista del filtro no es válido.");
        }
        if (filter != null && filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new BusinessException("La fecha inicial no puede ser posterior a la fecha final.");
        }
        CaseFilter normalized = new CaseFilter(query, state, analystId,
                filter == null ? null : filter.from(), filter == null ? null : filter.to());
        return read.execute(status -> new Page(repository.list(scope,page,size,normalized),
                repository.count(scope, normalized),page,size));
    }
    public Detail detail(long caseId) {
        var scope=access.readScope();
        return read.execute(status -> requiredDetail(scope,caseId));
    }
    public List<Analyst> analysts() { access.requireAssigner(); return access.eligibleAnalysts(); }
    public Detail assign(long caseId,Long analystId) {
        long actor=access.requireAssigner();
        if(analystId==null || analystId<=0) throw new BusinessException("Selecciona un analista habilitado.");
        // El lector de identidad conserva su frontera RO independiente, fuera de esta transaccion.
        if(access.eligibleAnalysts().stream().noneMatch(a -> a.personId()==analystId))
            throw new BusinessException("El analista seleccionado no está habilitado.");
        return write.execute(status -> {
            var scope=new Scope(actor,true);
            var current=repository.lock(scope,caseId);
            if(current==null) throw notFound();
            // Revalidar y bloquear el rol vigente en la misma transaccion de la asignacion.
            if(!repository.lockEnabledAnalyst(analystId))
                throw new BusinessException("El analista seleccionado no está habilitado.");
            if(("ASIGNADO".equals(current.state()) || "EN_REVISION".equals(current.state()))
                    && Objects.equals(current.analystId(),analystId)
                    && Objects.equals(current.assignerId(),actor) && current.assignedAt()!=null)
                return requiredDetail(scope,caseId);
            if(!"RECIBIDO".equals(current.state()) || repository.assign(caseId,analystId,actor,now())!=1)
                throw new Conflict();
            notifications.caseAssigned(caseId, analystId, actor);
            return requiredDetail(scope,caseId);
        });
    }
    public Detail start(long caseId) {
        long actor=access.requireAnalyst();
        return write.execute(status -> {
            var scope=new Scope(actor,false);
            var current=repository.lock(scope,caseId);
            if(current==null) throw notFound();
            if("EN_REVISION".equals(current.state()) && current.startedAt()!=null)
                return requiredDetail(scope,caseId);
            if(!"ASIGNADO".equals(current.state()) || repository.start(caseId,actor,now())!=1)
                throw new Conflict();
            notifications.caseStarted(caseId, actor);
            return requiredDetail(scope,caseId);
        });
    }
    private Detail requiredDetail(Scope scope,long id) {
        var result=repository.detail(scope,id);
        if(result==null) throw notFound();
        return result;
    }
    private ResourceNotFoundException notFound() { return new ResourceNotFoundException("No se encontró el caso disponible para este usuario."); }
    private LocalDateTime now() { return LocalDateTime.ofInstant(clock.instant(),ZoneId.of("America/Guayaquil")); }
}

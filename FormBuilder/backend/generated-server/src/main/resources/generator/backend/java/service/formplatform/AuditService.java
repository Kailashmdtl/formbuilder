package __PKG__.service.formplatform;

import __PKG__.domain.AuditLog;
import __PKG__.repository.AuditLogRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private final AuditLogRepository repository;

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    /** Written in its own transaction so that failed logins and denied actions are recorded too. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(String actor, String action, String entityType, Object entityId, String details) {
        AuditLog a = new AuditLog();
        a.actor = actor == null ? "anonymous" : truncate(actor, 100);
        a.action = action;
        a.entityType = entityType;
        a.entityId = entityId == null ? null : truncate(String.valueOf(entityId), 60);
        a.details = details == null ? null : truncate(details, 2000);
        a.createdAt = Instant.now();
        repository.save(a);
    }

    private static String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}

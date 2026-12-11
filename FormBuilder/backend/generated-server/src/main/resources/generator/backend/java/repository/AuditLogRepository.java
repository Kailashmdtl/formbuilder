package __PKG__.repository;

import __PKG__.domain.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    @Query(
        "select a from AuditLog a where (:actor is null or a.actor = :actor) and (:action is null or a.action = :action) " +
            "and (:entityType is null or a.entityType = :entityType) order by a.createdAt desc, a.id desc"
    )
    Page<AuditLog> search(String actor, String action, String entityType, Pageable pageable);
}

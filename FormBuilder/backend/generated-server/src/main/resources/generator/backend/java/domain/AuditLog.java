package __PKG__.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    public Long id;

    @Column(name = "actor", length = 100, nullable = false)
    public String actor;

    @Column(name = "action", length = 60, nullable = false)
    public String action;

    @Column(name = "entity_type", length = 60)
    public String entityType;

    @Column(name = "entity_id", length = 60)
    public String entityId;

    @Column(name = "details", length = 2000)
    public String details;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}

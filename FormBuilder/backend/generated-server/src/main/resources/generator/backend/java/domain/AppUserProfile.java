package __PKG__.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Application-specific account data that JHipster's user table does not have. */
@Entity
@Table(name = "app_user_profile")
public class AppUserProfile {

    @Id
    @Column(name = "user_id")
    public Long userId;

    @Column(name = "mobile", length = 30)
    public String mobile;

    @Column(name = "terms_accepted_at")
    public Instant termsAcceptedAt;

    /** Administrators only: may activate/deactivate and edit the users whose submissions they can see. */
    @Column(name = "can_manage_users", nullable = false)
    public boolean canManageUsers;

    @Column(name = "created_by", length = 100)
    public String createdBy;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}

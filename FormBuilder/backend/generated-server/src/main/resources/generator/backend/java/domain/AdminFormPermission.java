package __PKG__.domain;

import jakarta.persistence.*;

/** What an administrator may do with the submissions of one form. */
@Entity
@Table(name = "admin_form_permission")
public class AdminFormPermission {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    public Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "admin_id")
    public User admin;

    @Column(name = "form_key", length = 80, nullable = false)
    public String formKey;

    @Column(name = "can_view", nullable = false)
    public boolean canView;

    @Column(name = "can_edit", nullable = false)
    public boolean canEdit;

    @Column(name = "can_approve", nullable = false)
    public boolean canApprove;

    @Column(name = "can_delete", nullable = false)
    public boolean canDelete;

    @Column(name = "can_export", nullable = false)
    public boolean canExport;
}

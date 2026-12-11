package __PKG__.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** One submission of a form: links the form's data record to the user who submitted it, with its review status. */
@Entity
@Table(name = "form_submission")
public class AppFormSubmission {

    public static final String PENDING = "PENDING";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    public Long id;

    @Column(name = "form_key", length = 80, nullable = false)
    public String formKey;

    @Column(name = "record_id", nullable = false)
    public Long recordId;

    @ManyToOne(optional = false)
    @JoinColumn(name = "owner_id")
    public User owner;

    @Column(name = "status", length = 20, nullable = false)
    public String status;

    @Column(name = "review_comment", length = 1000)
    public String reviewComment;

    @Column(name = "reviewed_by", length = 100)
    public String reviewedBy;

    @Column(name = "reviewed_at")
    public Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    public Instant updatedAt;
}

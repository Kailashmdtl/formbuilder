package __PKG__.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Every change to a submission: who did what, when, and a snapshot of the data. */
@Entity
@Table(name = "submission_history")
public class SubmissionHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    public Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "submission_id")
    public AppFormSubmission submission;

    @Column(name = "actor", length = 100, nullable = false)
    public String actor;

    @Column(name = "action", length = 30, nullable = false)
    public String action;

    @Column(name = "status", length = 20)
    public String status;

    @Column(name = "comment", length = 1000)
    public String comment;

    @Lob
    @Column(name = "data_json")
    public String dataJson;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}

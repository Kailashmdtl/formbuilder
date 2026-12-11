package __PKG__.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Single-use, expiring token for password reset or e-mail verification. Only the SHA-256 hash is stored. */
@Entity
@Table(name = "password_reset_token")
public class PasswordResetToken {

    public static final String RESET = "RESET";
    public static final String VERIFY = "VERIFY";

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    public Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    public User user;

    @Column(name = "token_hash", length = 64, nullable = false, unique = true)
    public String tokenHash;

    @Column(name = "purpose", length = 10, nullable = false)
    public String purpose;

    @Column(name = "expires_at", nullable = false)
    public Instant expiresAt;

    @Column(name = "used_at")
    public Instant usedAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;
}
